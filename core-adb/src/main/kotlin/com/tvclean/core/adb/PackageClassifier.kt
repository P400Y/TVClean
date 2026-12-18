package com.tvclean.core.adb

enum class PackageOrigin {
    SYSTEM_CORE,
    MANUFACTURER,
    THIRD_PARTY
}

enum class PackageRisk {
    SAFE_TO_REVIEW,
    CAUTION,
    SYSTEM_CRITICAL
}

data class ClassifiedPackage(
    val packageName: String,
    val displayName: String,
    val apkPath: String,
    val origin: PackageOrigin,
    val risk: PackageRisk,
    val isDisabled: Boolean,
    val advisory: String
)

/**
 * Classifies installed Android TV / Google TV packages into SAFE_TO_REVIEW,
 * CAUTION, and SYSTEM_CRITICAL so critical OS, input, networking, and launcher
 * services cannot be removed accidentally.
 */
object PackageClassifier {

    private val criticalPrefixes = listOf(
        "android",
        "com.android.systemui",
        "com.android.settings",
        "com.android.tv.settings",
        "com.android.tv",
        "com.android.tv.provision",
        "com.android.providers.",
        "com.android.inputmethod",
        "com.android.bluetooth",
        "com.android.networkstack",
        "com.android.wifi",
        "com.android.captiveportallogin",
        "com.android.permissioncontroller",
        "com.android.packageinstaller",
        "com.android.shell",
        "com.android.se",
        "com.android.keychain",
        "com.android.certinstaller",
        "com.android.webview",
        "com.android.documentsui",
        "com.android.externalstorage",
        "com.android.localtransport",
        "com.android.dynsystem",
        "com.android.vpndialogs",
        "com.android.server.telecom",
        "com.google.android.gms",
        "com.google.android.gsf",
        "com.google.android.webview",
        "com.google.android.permissioncontroller",
        "com.google.android.packageinstaller",
        "com.google.android.inputmethod",
        "com.google.android.tv.remote.service",
        "com.google.android.ext.services",
        "com.google.android.ext.shared",
        "com.google.android.onetimeinitializer",
        "com.google.android.partnersetup",
        "com.google.android.configupdater"
    )

    private val criticalSystemKeywords = listOf(
        "widevine", "drm", "mediatek", "amlogic", "realtek", "qualcomm", "broadcom",
        "bluetooth", "wifi", "network", "hdmi", "cec", "remote", "audio", "display", "hardware", "hal"
    )

    private val cautionPackages = setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.google.android.katniss",
        "com.google.android.tts",
        "com.android.vending",
        "com.google.android.backdrop",
        "com.google.android.sss.authbridge"
    )

    private val knownSafeBloatware = mapOf(
        "com.google.android.videos" to "Google Play Movies & TV (Legacy)",
        "com.google.android.music" to "Google Play Music (Deprecated)",
        "com.google.android.youtube.tvmusic" to "YouTube Music TV",
        "com.amazon.amazonvideo.livingroom" to "Prime Video Preload",
        "com.netflix.ninja" to "Netflix Preload",
        "com.disney.disneyplus" to "Disney+ Preload",
        "com.android.tv.feedback" to "TV Feedback Reporter",
        "com.google.android.feedback" to "Google Feedback Agent",
        "com.google.android.marvin.talkback" to "Accessibility TalkBack (Only remove if unused)",
        "com.tcl.partnercustomizer" to "TCL Partner Promo Service",
        "com.sony.dtv.promotions" to "Sony Promotions Overlay",
        "com.xiaomi.mitv.shop" to "Xiaomi TV Store"
    )

    fun classify(packageName: String, apkPath: String = "", isDisabled: Boolean = false): ClassifiedPackage {
        val isSystemPath = apkPath.startsWith("/system/") ||
            apkPath.startsWith("/vendor/") ||
            apkPath.startsWith("/product/") ||
            apkPath.startsWith("/system_ext/")

        val origin = when {
            packageName == "android" || packageName.startsWith("com.android.") -> PackageOrigin.SYSTEM_CORE
            isSystemPath -> PackageOrigin.MANUFACTURER
            else -> PackageOrigin.THIRD_PARTY
        }

        val risk = if (RustCoreBridge.isNativeLoaded) {
            when (RustCoreBridge.nativeClassifyPackageRisk(packageName, apkPath, isDisabled)) {
                2 -> PackageRisk.SYSTEM_CRITICAL
                1 -> PackageRisk.CAUTION
                else -> PackageRisk.SAFE_TO_REVIEW
            }
        } else {
            val matchesCriticalPrefix = packageName == "android" ||
                criticalPrefixes.any { prefix ->
                    packageName == prefix || (prefix.endsWith(".") && packageName.startsWith(prefix))
                }

            val matchesCriticalHardware = isSystemPath && criticalSystemKeywords.any { kw ->
                packageName.contains(kw, ignoreCase = true)
            }

            val isCritical = matchesCriticalPrefix || matchesCriticalHardware

            when {
                isCritical -> PackageRisk.SYSTEM_CRITICAL
                cautionPackages.contains(packageName) ||
                    packageName.contains("launcher", ignoreCase = true) ||
                    packageName.contains("tuner", ignoreCase = true) -> PackageRisk.CAUTION
                else -> PackageRisk.SAFE_TO_REVIEW
            }
        }

        val friendlyName = knownSafeBloatware[packageName] ?: deriveFriendlyName(packageName)

        val advisory = when (risk) {
            PackageRisk.SYSTEM_CRITICAL ->
                "Protected core OS, networking, security, or input component. Removal is blocked to prevent breaking your TV."
            PackageRisk.CAUTION ->
                "Affects TV launcher, voice assistant, CEC/HDMI inputs, or Play Store. Review carefully and verify a fallback launcher before disabling."
            PackageRisk.SAFE_TO_REVIEW ->
                "Optional preinstalled app, promotional service, or third-party application. Safe to disable or uninstall for user 0."
        }

        return ClassifiedPackage(
            packageName = packageName,
            displayName = friendlyName,
            apkPath = apkPath,
            origin = origin,
            risk = risk,
            isDisabled = isDisabled,
            advisory = advisory
        )
    }

    private fun deriveFriendlyName(pkg: String): String {
        val segment = pkg.substringAfterLast('.').ifBlank { pkg }
        return segment.replaceFirstChar { it.uppercase() }
    }
}
