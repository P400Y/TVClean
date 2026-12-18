package com.tvclean.app.data

import com.tvclean.app.adb.AndroidTcpTransport
import com.tvclean.core.adb.AdbConnection
import com.tvclean.core.adb.AdbFailure
import com.tvclean.core.adb.AdbPairingProtocol
import com.tvclean.core.adb.ClassifiedPackage
import com.tvclean.core.adb.CommandValidator
import com.tvclean.core.adb.PackageClassifier
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ConnectedTvInfo(
    val host: String,
    val port: Int,
    val modelName: String,
    val manufacturer: String,
    val androidVersion: String,
    val sdkInt: Int,
    val deviceCode: String,
    val storageUsedKb: Long,
    val storageTotalKb: Long
)

data class MemoryDiagnostics(
    val totalKb: Long,
    val availableKb: Long,
    val uptimeSeconds: Long,
    val processSummary: List<String>
)

data class AdPrivacyStatus(
    val privateDnsMode: String,
    val privateDnsSpecifier: String,
    val limitAdTracking: Boolean,
    val adbEnabled: Boolean
)

data class DisplayLauncherStatus(
    val defaultLauncherComponent: String,
    val windowAnimationScale: Float,
    val transitionAnimationScale: Float,
    val animatorDurationScale: Float,
    val fontScale: Float,
    val densityOutput: String
)

data class DiskStatsEntry(
    val packageName: String,
    val appSizeBytes: Long,
    val dataSizeBytes: Long,
    val cacheSizeBytes: Long
)

class TvCleanRepository(
    private val credentialStore: SecureCredentialStore,
    private val database: TvCleanDatabase
) {
    private var activeConnection: AdbConnection? = null

    private val _connectedTv = MutableStateFlow<ConnectedTvInfo?>(null)
    val connectedTv: StateFlow<ConnectedTvInfo?> = _connectedTv.asStateFlow()

    val savedTvs: Flow<List<SavedTvEntity>> = database.savedTvDao().observeAll()
    val operationLogs: Flow<List<OperationLogEntity>> = database.operationLogDao().observeRecent()

    suspend fun pairTv(host: String, pairingPort: Int, pairingCode: String): Result<Unit> {
        val identity = credentialStore.getOrCreateIdentity()
        val result = AdbPairingProtocol.pair(
            host = host,
            pairingPort = pairingPort,
            pairingCode = pairingCode,
            crypto = identity
        )
        logAction(
            host = host,
            category = "PAIRING",
            summary = if (result.isSuccess) "Paired TV over TLS/SPAKE2" else "Pairing failed",
            command = "adb pair $host:$pairingPort [6-digit code omitted]",
            succeeded = result.isSuccess,
            output = result.exceptionOrNull()?.message ?: "Paired successfully",
            undoHint = null
        )
        return result
    }

    suspend fun connectTv(host: String, connectPort: Int): Result<ConnectedTvInfo> {
        CommandValidator.validateHost(host).getOrElse { return Result.failure(it) }
        CommandValidator.validatePort(connectPort).getOrElse { return Result.failure(it) }

        disconnect()
        val transport = AndroidTcpTransport.open(host.trim(), connectPort)
            .getOrElse { return Result.failure(it) }
        val connection = AdbConnection(transport, credentialStore.getOrCreateIdentity())
        connection.connect().getOrElse { err ->
            connection.close()
            return Result.failure(err)
        }

        activeConnection = connection
        val infoResult = refreshDeviceInfo(host.trim(), connectPort)
        if (infoResult.isSuccess) {
            val info = infoResult.getOrThrow()
            _connectedTv.value = info
            database.savedTvDao().upsert(
                SavedTvEntity(
                    host = info.host,
                    lastConnectPort = info.port,
                    modelName = info.modelName,
                    manufacturer = info.manufacturer,
                    androidVersion = info.androidVersion,
                    lastConnectedEpochMs = System.currentTimeMillis()
                )
            )
            logAction(
                host = info.host,
                category = "CONNECTION",
                summary = "Connected to ${info.manufacturer} ${info.modelName}",
                command = "adb connect ${info.host}:${info.port}",
                succeeded = true,
                output = "Android ${info.androidVersion} (SDK ${info.sdkInt})",
                undoHint = null
            )
        }
        return infoResult
    }

    fun disconnect() {
        activeConnection?.close()
        activeConnection = null
        _connectedTv.value = null
    }

    suspend fun refreshDeviceInfo(host: String, port: Int): Result<ConnectedTvInfo> {
        val propsRaw = runValidated(CommandValidator.getDeviceProps(), log = false)
            .getOrElse { return Result.failure(it) }
        val lines = propsRaw.lines().map { it.trim() }
        val model = lines.getOrNull(0)?.ifBlank { "Android TV" } ?: "Android TV"
        val manufacturer = lines.getOrNull(1)?.ifBlank { "Unknown" } ?: "Unknown"
        val androidVer = lines.getOrNull(2)?.ifBlank { "Unknown" } ?: "Unknown"
        val sdkInt = lines.getOrNull(3)?.toIntOrNull() ?: 0
        val deviceCode = lines.getOrNull(4)?.ifBlank { "tv" } ?: "tv"

        val dfRaw = runValidated(CommandValidator.getStorageDf(), log = false).getOrNull().orEmpty()
        val (totalKb, usedKb) = parseDfData(dfRaw)

        val info = ConnectedTvInfo(
            host = host,
            port = port,
            modelName = model,
            manufacturer = manufacturer,
            androidVersion = androidVer,
            sdkInt = sdkInt,
            deviceCode = deviceCode,
            storageUsedKb = usedKb,
            storageTotalKb = totalKb
        )
        _connectedTv.value = info
        return Result.success(info)
    }

    suspend fun scanPackages(): Result<List<ClassifiedPackage>> {
        val raw = runValidated(CommandValidator.listInstalledPackages(), log = false)
            .getOrElse { return Result.failure(it) }
        val sections = raw.split("---DISABLED---")
        val allLines = sections.getOrNull(0).orEmpty().lines()
        val disabledSet = sections.getOrNull(1).orEmpty().lines()
            .mapNotNull { line -> line.removePrefix("package:").trim().takeIf { it.isNotEmpty() } }
            .toSet()

        val packages = allLines.mapNotNull { line ->
            val trimmed = line.trim()
            if (!trimmed.startsWith("package:")) return@mapNotNull null
            val body = trimmed.removePrefix("package:")
            val idx = body.lastIndexOf('=')
            if (idx <= 0) return@mapNotNull null
            val apkPath = body.substring(0, idx)
            val pkgName = body.substring(idx + 1)
            PackageClassifier.classify(
                packageName = pkgName,
                apkPath = apkPath,
                isDisabled = disabledSet.contains(pkgName)
            )
        }.sortedWith(compareBy({ it.risk.ordinal }, { it.displayName.lowercase() }))

        return Result.success(packages)
    }

    suspend fun scanDiskStats(): Result<List<DiskStatsEntry>> {
        val raw = runValidated(CommandValidator.getDiskStats(), log = false)
            .getOrElse { return Result.failure(it) }
        val namesLine = raw.lines().firstOrNull { it.startsWith("Package Names:") }
        val appSizesLine = raw.lines().firstOrNull { it.startsWith("App Sizes:") }
        val dataSizesLine = raw.lines().firstOrNull { it.startsWith("App Data Sizes:") }
        val cacheSizesLine = raw.lines().firstOrNull { it.startsWith("Cache Sizes:") }
        if (namesLine == null || appSizesLine == null) {
            return Result.success(emptyList())
        }

        val names = parseBracketList(namesLine.substringAfter(':'))
        val appSizes = parseBracketList(appSizesLine.substringAfter(':')).map { it.toLongOrNull() ?: 0L }
        val dataSizes = parseBracketList(dataSizesLine?.substringAfter(':').orEmpty()).map { it.toLongOrNull() ?: 0L }
        val cacheSizes = parseBracketList(cacheSizesLine?.substringAfter(':').orEmpty()).map { it.toLongOrNull() ?: 0L }

        val entries = names.mapIndexed { index, pkg ->
            DiskStatsEntry(
                packageName = pkg.trim('"'),
                appSizeBytes = appSizes.getOrElse(index) { 0L },
                dataSizeBytes = dataSizes.getOrElse(index) { 0L },
                cacheSizeBytes = cacheSizes.getOrElse(index) { 0L }
            )
        }.sortedByDescending { it.appSizeBytes + it.dataSizeBytes + it.cacheSizeBytes }

        return Result.success(entries)
    }

    suspend fun fetchAdPrivacyStatus(): Result<AdPrivacyStatus> {
        val raw = runValidated(CommandValidator.getAdAndDnsSettings(), log = false)
            .getOrElse { return Result.failure(it) }
        val lines = raw.lines().map { it.trim() }
        return Result.success(
            AdPrivacyStatus(
                privateDnsMode = lines.getOrNull(0)?.takeUnless { it == "null" } ?: "opportunistic",
                privateDnsSpecifier = lines.getOrNull(1)?.takeUnless { it == "null" } ?: "",
                limitAdTracking = lines.getOrNull(2) == "1",
                adbEnabled = lines.getOrNull(3) == "1"
            )
        )
    }

    suspend fun fetchMemoryDiagnostics(): Result<MemoryDiagnostics> {
        val memRaw = runValidated(CommandValidator.getMemoryAndUptime(), log = false)
            .getOrElse { return Result.failure(it) }
        val parts = memRaw.split("---")
        val memLines = parts.getOrNull(0).orEmpty().lines()
        val memTotal = memLines.firstOrNull { it.startsWith("MemTotal:") }
            ?.replace(Regex("[^0-9]"), "")?.toLongOrNull() ?: 0L
        val memAvail = memLines.firstOrNull { it.startsWith("MemAvailable:") }
            ?.replace(Regex("[^0-9]"), "")?.toLongOrNull() ?: 0L
        val uptimeSec = parts.getOrNull(1).orEmpty().trim().split(" ").firstOrNull()
            ?.toDoubleOrNull()?.toLong() ?: 0L

        val procs = runValidated(CommandValidator.getRunningProcesses(), log = false)
            .getOrNull().orEmpty().lines().map { it.trim() }.filter { it.isNotEmpty() }

        return Result.success(
            MemoryDiagnostics(
                totalKb = memTotal,
                availableKb = memAvail,
                uptimeSeconds = uptimeSec,
                processSummary = procs
            )
        )
    }

    suspend fun fetchDisplayLauncherStatus(): Result<DisplayLauncherStatus> {
        val raw = runValidated(CommandValidator.getDisplayAndLauncherInfo(), log = false)
            .getOrElse { return Result.failure(it) }
        val lines = raw.lines().map { it.trim() }
        return Result.success(
            DisplayLauncherStatus(
                defaultLauncherComponent = lines.getOrNull(0).orEmpty().ifBlank { "Unknown" },
                windowAnimationScale = lines.getOrNull(1)?.toFloatOrNull() ?: 1.0f,
                transitionAnimationScale = lines.getOrNull(2)?.toFloatOrNull() ?: 1.0f,
                animatorDurationScale = lines.getOrNull(3)?.toFloatOrNull() ?: 1.0f,
                fontScale = lines.getOrNull(4)?.toFloatOrNull() ?: 1.0f,
                densityOutput = lines.drop(5).joinToString(" ").ifBlank { "Default" }
            )
        )
    }

    suspend fun executeConfirmedCommand(
        category: String,
        summary: String,
        command: CommandValidator.ValidatedCommand
    ): Result<String> = runValidated(command, log = true, category = category, summary = summary)

    private suspend fun runValidated(
        validated: CommandValidator.ValidatedCommand,
        log: Boolean,
        category: String = "SYSTEM",
        summary: String = validated.explanation
    ): Result<String> {
        val conn = activeConnection ?: return Result.failure(
            AdbFailure.Disconnected("Connect to a television first.")
        )
        val res = conn.executeShell(validated)
        if (res.isFailure) {
            val err = res.exceptionOrNull()
            if (err is AdbFailure.Disconnected) {
                _connectedTv.value = null
            }
        }
        if (log) {
            logAction(
                host = _connectedTv.value?.host ?: "unknown",
                category = category,
                summary = summary,
                command = validated.command,
                succeeded = res.isSuccess,
                output = res.getOrNull()?.take(300) ?: res.exceptionOrNull()?.message.orEmpty(),
                undoHint = validated.reversibleNote
            )
        }
        return res
    }

    private suspend fun logAction(
        host: String,
        category: String,
        summary: String,
        command: String,
        succeeded: Boolean,
        output: String,
        undoHint: String?
    ) {
        database.operationLogDao().insert(
            OperationLogEntity(
                tvHost = host,
                category = category,
                summary = summary,
                adbCommand = command,
                succeeded = succeeded,
                outputSnippet = output.ifBlank { "OK" },
                undoCommandHint = undoHint,
                timestampEpochMs = System.currentTimeMillis()
            )
        )
    }

    private fun parseDfData(raw: String): Pair<Long, Long> {
        val dataLine = raw.lines().lastOrNull { it.contains("/data") || it.trim().startsWith("/") } ?: return 0L to 0L
        val cols = dataLine.trim().split(Regex("\\s+"))
        val total = cols.getOrNull(1)?.toLongOrNull() ?: 0L
        val used = cols.getOrNull(2)?.toLongOrNull() ?: 0L
        return total to used
    }

    private fun parseBracketList(raw: String): List<String> {
        val trimmed = raw.trim().removePrefix("[").removeSuffix("]")
        if (trimmed.isBlank()) return emptyList()
        return trimmed.split(",").map { it.trim() }
    }
}
