package com.tvclean.core.adb

/**
 * Validates all network inputs, package identifiers, and restricts ADB shell
 * operations strictly to TVClean's allowlisted commands.
 * Never accepts arbitrary user shell strings. Never emits `pm clear` for cache cleanup.
 */
object CommandValidator {
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)$"
    )
    private val HOSTNAME_REGEX = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9-]+)*$")
    private val PACKAGE_REGEX = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+$")
    private val DNS_HOST_REGEX = Regex("^[a-zA-Z0-9]([a-zA-Z0-9-]{0,61}[a-zA-Z0-9])?(\\.[a-zA-Z0-9-]{1,63})+$")
    private val PAIRING_CODE_REGEX = Regex("^\\d{6}$")
    private val PERMISSION_REGEX = Regex("^[a-zA-Z0-9_.]+$")

    class ValidatedCommand internal constructor(
        val command: String,
        val explanation: String,
        val reversibleNote: String?
    )

    fun validateHost(host: String): Result<String> {
        val trimmed = host.trim()
        return if (IPV4_REGEX.matches(trimmed) || HOSTNAME_REGEX.matches(trimmed)) {
            Result.success(trimmed)
        } else {
            Result.failure(AdbFailure.InvalidAddress("Enter a valid TV IPv4 address (e.g. 192.168.1.45)."))
        }
    }

    fun validatePort(port: Int): Result<Int> {
        return if (port in 1..65535) {
            Result.success(port)
        } else {
            Result.failure(AdbFailure.InvalidAddress("Port must be between 1 and 65535."))
        }
    }

    fun validatePairingCode(code: String): Result<String> {
        val trimmed = code.trim()
        return if (PAIRING_CODE_REGEX.matches(trimmed)) {
            Result.success(trimmed)
        } else {
            Result.failure(AdbFailure.PairingRejected("Wireless Debugging pairing code must be exactly 6 digits."))
        }
    }

    fun validatePackageName(packageName: String): Result<String> {
        val trimmed = packageName.trim()
        return if (PACKAGE_REGEX.matches(trimmed) && trimmed.length <= 180) {
            Result.success(trimmed)
        } else {
            Result.failure(AdbFailure.UnsupportedCommand(trimmed, "Invalid Android package name"))
        }
    }

    // --- Read-only Diagnostic Commands ---
    fun getDeviceProps(): ValidatedCommand = ValidatedCommand(
        command = "getprop ro.product.model; getprop ro.product.manufacturer; getprop ro.build.version.release; getprop ro.build.version.sdk; getprop ro.product.device",
        explanation = "Reads television model, manufacturer, and Android TV version.",
        reversibleNote = null
    )

    fun getStorageDf(): ValidatedCommand = ValidatedCommand(
        command = "df -k /data",
        explanation = "Reads available and used internal /data partition space.",
        reversibleNote = null
    )

    fun getMemoryAndUptime(): ValidatedCommand = ValidatedCommand(
        command = "cat /proc/meminfo | head -n 5; echo '---'; cat /proc/uptime",
        explanation = "Reads real Linux memory counters and device uptime.",
        reversibleNote = null
    )

    fun getRunningProcesses(): ValidatedCommand = ValidatedCommand(
        command = "dumpsys activity processes | grep -E 'Proc #|pers=' | head -n 30",
        explanation = "Inspects active application processes permitted by shell.",
        reversibleNote = null
    )

    fun listInstalledPackages(): ValidatedCommand = ValidatedCommand(
        command = "pm list packages -f; echo '---DISABLED---'; pm list packages -d",
        explanation = "Scans installed packages, APK paths, and currently disabled packages.",
        reversibleNote = null
    )

    fun getDiskStats(): ValidatedCommand = ValidatedCommand(
        command = "dumpsys diskstats",
        explanation = "Reads Android diskstats package size summary where supported.",
        reversibleNote = null
    )

    fun getAdAndDnsSettings(): ValidatedCommand = ValidatedCommand(
        command = "settings get global private_dns_mode; settings get global private_dns_specifier; settings get secure limit_ad_tracking; settings get global adb_enabled",
        explanation = "Reads current Private DNS and Android ad tracking preference settings.",
        reversibleNote = null
    )

    fun getDisplayAndLauncherInfo(): ValidatedCommand = ValidatedCommand(
        command = "cmd package resolve-activity --brief -c android.intent.category.HOME -a android.intent.action.MAIN; settings get global window_animation_scale; settings get global transition_animation_scale; settings get global animator_duration_scale; settings get system font_scale; wm density",
        explanation = "Reads current default TV launcher, animation scales, font scale, and display density.",
        reversibleNote = null
    )

    fun getPackagePermissions(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        return Result.success(
            ValidatedCommand(
                command = "dumpsys package $pkg | grep -E 'granted=(true|false)' | head -n 40",
                explanation = "Inspects granted runtime permissions for $pkg.",
                reversibleNote = null
            )
        )
    }

    // --- Safe Mutating Operations (Require Explicit User Confirmation) ---
    fun setPrivateDns(mode: String, hostname: String?): Result<ValidatedCommand> {
        return when (mode) {
            "off", "opportunistic" -> Result.success(
                ValidatedCommand(
                    command = "settings put global private_dns_mode $mode; settings delete global private_dns_specifier",
                    explanation = "Sets Private DNS mode to '$mode'.",
                    reversibleNote = "Restore anytime via 'Reset Private DNS to Automatic'."
                )
            )
            "hostname" -> {
                val host = hostname?.trim().orEmpty()
                if (!DNS_HOST_REGEX.matches(host)) {
                    return Result.failure(AdbFailure.InvalidAddress("Invalid Private DNS hostname (example: dns.adguard-dns.com)."))
                }
                Result.success(
                    ValidatedCommand(
                        command = "settings put global private_dns_mode hostname; settings put global private_dns_specifier $host",
                        explanation = "Routes TV DNS queries over TLS (DoT) to $host to reduce supported network-level ad/tracker domains.",
                        reversibleNote = "Restore anytime via 'Reset Private DNS to Automatic'."
                    )
                )
            }
            else -> Result.failure(AdbFailure.UnsupportedCommand(mode, "Unsupported Private DNS mode"))
        }
    }

    fun setLimitAdTracking(enabled: Boolean): ValidatedCommand {
        val value = if (enabled) 1 else 0
        return ValidatedCommand(
            command = "settings put secure limit_ad_tracking $value",
            explanation = if (enabled) "Requests Android apps to limit personalised ad tracking." else "Re-enables personalised ad tracking preference.",
            reversibleNote = "Toggle back anytime in TVClean Remove Ads."
        )
    }

    fun revertAllAdSettings(): ValidatedCommand = ValidatedCommand(
        command = "settings put global private_dns_mode opportunistic; settings delete global private_dns_specifier; settings put secure limit_ad_tracking 0",
        explanation = "Reverts both Private DNS and personalised ad tracking back to your television's original default settings.",
        reversibleNote = "Re-enable ad filtering anytime in Remove Ads."
    )

    fun openPlayStoreForPackage(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        return Result.success(
            ValidatedCommand(
                command = "am start -a android.intent.action.VIEW -d market://details?id=$pkg",
                explanation = "Opens $pkg on Google Play Store on your television so you can reinstall it.",
                reversibleNote = null
            )
        )
    }

    fun trimCachesSafe(): ValidatedCommand = ValidatedCommand(
        command = "pm trim-caches 999999999999",
        explanation = "Asks Android's PackageManager to reclaim safe temporary cache files without clearing any app user data or logins (never uses pm clear).",
        reversibleNote = "Apps automatically regenerate caches when reopened."
    )

    fun disablePackage(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        if (PackageClassifier.classify(pkg).risk == PackageRisk.SYSTEM_CRITICAL) {
            return Result.failure(
                AdbFailure.InsufficientPrivileges("Blocked: $pkg is System Critical and protected from accidental removal.")
            )
        }
        return Result.success(
            ValidatedCommand(
                command = "pm disable-user --user 0 $pkg",
                explanation = "Disables $pkg for the current TV user without deleting its APK or data.",
                reversibleNote = "Reversible anytime using 'pm enable $pkg' in TVClean."
            )
        )
    }

    fun enablePackage(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        return Result.success(
            ValidatedCommand(
                command = "pm enable $pkg",
                explanation = "Re-enables previously disabled package $pkg.",
                reversibleNote = null
            )
        )
    }

    fun uninstallForCurrentUser(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        if (PackageClassifier.classify(pkg).risk == PackageRisk.SYSTEM_CRITICAL) {
            return Result.failure(
                AdbFailure.InsufficientPrivileges("Blocked: $pkg is System Critical and protected from removal.")
            )
        }
        return Result.success(
            ValidatedCommand(
                command = "pm uninstall -k --user 0 $pkg",
                explanation = "Removes $pkg for user 0 while keeping cache/app data markers (-k) for safer recovery.",
                reversibleNote = "Restore system apps anytime using 'cmd package install-existing $pkg'."
            )
        )
    }

    fun restoreExistingPackage(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        return Result.success(
            ValidatedCommand(
                command = "cmd package install-existing $pkg",
                explanation = "Reinstalls preinstalled system package $pkg for user 0.",
                reversibleNote = null
            )
        )
    }

    fun setAnimationScales(scale: Float): Result<ValidatedCommand> {
        if (scale !in listOf(0.0f, 0.5f, 1.0f)) {
            return Result.failure(AdbFailure.UnsupportedCommand("scale=$scale", "Allowed animation scales: 0.0, 0.5, 1.0"))
        }
        return Result.success(
            ValidatedCommand(
                command = "settings put global window_animation_scale $scale; settings put global transition_animation_scale $scale; settings put global animator_duration_scale $scale",
                explanation = "Sets TV UI animation duration scale to ${scale}x for snappier menu transitions.",
                reversibleNote = "Restore default 1.0x anytime in Performance."
            )
        )
    }

    fun revokeRuntimePermission(packageName: String, permission: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        val perm = permission.trim()
        if (!PERMISSION_REGEX.matches(perm) || !perm.startsWith("android.permission.")) {
            return Result.failure(AdbFailure.UnsupportedCommand(perm, "Invalid Android runtime permission name"))
        }
        return Result.success(
            ValidatedCommand(
                command = "pm revoke $pkg $perm",
                explanation = "Revokes $perm from $pkg.",
                reversibleNote = "Re-grant via 'pm grant $pkg $perm' or inside TV Settings -> Apps."
            )
        )
    }

    fun setFontScale(scale: Float): Result<ValidatedCommand> {
        if (scale !in listOf(0.85f, 1.0f, 1.15f, 1.3f)) {
            return Result.failure(AdbFailure.UnsupportedCommand("font_scale=$scale", "Allowed font scales: 0.85, 1.0, 1.15, 1.3"))
        }
        return Result.success(
            ValidatedCommand(
                command = "settings put system font_scale $scale",
                explanation = "Adjusts television interface text scale to ${scale}x.",
                reversibleNote = "Restore default 1.0x anytime in TV Customisation."
            )
        )
    }

    fun setScreensaverEnabled(enabled: Boolean): ValidatedCommand {
        val value = if (enabled) 1 else 0
        return ValidatedCommand(
            command = "settings put secure screensaver_enabled $value",
            explanation = if (enabled) "Enables Android TV ambient screensaver." else "Disables Android TV ambient screensaver.",
            reversibleNote = "Toggle back anytime in TV Customisation."
        )
    }

    fun setTvCleanAsHomeLauncher(): ValidatedCommand = ValidatedCommand(
        command = "cmd package set-home-activity com.tvclean.launcher/.TvLauncherActivity",
        explanation = "Sets TVClean Launcher (com.tvclean.launcher) as the active Android TV Home screen. Only run after sideloading :tvclean-launcher.",
        reversibleNote = "Restore the stock launcher anytime via TV Settings or 'pm enable' / 'cmd package set-home-activity'."
    )

    fun applyTvCleanTheme(preset: String, timeMode: String, weather: String): Result<ValidatedCommand> {
        val allowedPresets = setOf("apple_tv", "minimal_dock", "one_ui_tv", "grid_pro")
        val allowedTimes = setOf("auto", "morning", "afternoon", "evening", "night")
        val allowedWeather = setOf("clear", "rain")
        if (preset !in allowedPresets || timeMode !in allowedTimes || weather !in allowedWeather) {
            return Result.failure(AdbFailure.UnsupportedCommand(preset, "Invalid TVClean launcher theme parameters"))
        }
        return Result.success(
            ValidatedCommand(
                command = "am start -n com.tvclean.launcher/.TvLauncherActivity --es preset $preset --es time_mode $timeMode --es weather $weather",
                explanation = "Applies the $preset Home UI preset and dynamic wallpaper ($timeMode, $weather) to TVClean Launcher on your TV.",
                reversibleNote = "Change preset or wallpaper anytime inside TVClean Launcher or TV Customisation."
            )
        )
    }

    fun launchTvApp(packageName: String): Result<ValidatedCommand> {
        val pkg = validatePackageName(packageName).getOrElse { return Result.failure(it) }
        return Result.success(
            ValidatedCommand(
                command = "monkey -p $pkg -c android.intent.category.LEANBACK_LAUNCHER 1 || monkey -p $pkg -c android.intent.category.LAUNCHER 1",
                explanation = "Opens $pkg directly on your television.",
                reversibleNote = null
            )
        )
    }

    fun launchTvSettings(): ValidatedCommand = ValidatedCommand(
        command = "am start -a android.settings.SETTINGS",
        explanation = "Opens the native Android TV Settings screen on your television.",
        reversibleNote = null
    )
}
