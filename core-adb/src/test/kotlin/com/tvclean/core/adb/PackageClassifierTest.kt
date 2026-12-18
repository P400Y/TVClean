package com.tvclean.core.adb

import org.junit.Assert.assertEquals
import org.junit.Test

class PackageClassifierTest {
    @Test
    fun classifiesSystemCoreAsCritical() {
        val classified = PackageClassifier.classify("com.android.systemui", "/system/priv-app/SystemUI/SystemUI.apk")
        assertEquals(PackageRisk.SYSTEM_CRITICAL, classified.risk)
        assertEquals(PackageOrigin.SYSTEM_CORE, classified.origin)
    }

    @Test
    fun classifiesLauncherPackagesAsCaution() {
        val classified = PackageClassifier.classify("com.google.android.tvlauncher", "/product/priv-app/TVLauncher/TVLauncher.apk")
        assertEquals(PackageRisk.CAUTION, classified.risk)
        assertEquals(PackageOrigin.MANUFACTURER, classified.origin)
    }

    @Test
    fun classifiesPreloadPromoAsSafeToReview() {
        val classified = PackageClassifier.classify("com.tcl.partnercustomizer", "/vendor/app/Partner/Partner.apk")
        assertEquals(PackageRisk.SAFE_TO_REVIEW, classified.risk)
        assertEquals(PackageOrigin.MANUFACTURER, classified.origin)
    }

    @Test
    fun protectsTvRemoteAndHardwarePackagesAsCritical() {
        val remote = PackageClassifier.classify("com.google.android.tv.remote.service", "/system/priv-app/TvRemote/TvRemote.apk")
        val hdmi = PackageClassifier.classify("com.sony.dtv.hdmi.control", "/vendor/app/HdmiControl/HdmiControl.apk")
        assertEquals(PackageRisk.SYSTEM_CRITICAL, remote.risk)
        assertEquals(PackageRisk.SYSTEM_CRITICAL, hdmi.risk)
    }
}
