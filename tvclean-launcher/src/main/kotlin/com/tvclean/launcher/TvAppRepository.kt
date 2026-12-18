package com.tvclean.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import java.util.Calendar

data class TvAppItem(
    val packageName: String,
    val label: String,
    val categoryGroup: String
)

enum class LauncherPreset(val id: String, val label: String, val subtitle: String) {
    APPLE_TV("apple_tv", "Apple TV", "Centered glass bar & 16:9 frosted tiles"),
    MINIMAL_DOCK("minimal_dock", "Minimal Dock", "Open dynamic wallpaper with floating dock"),
    ONE_UI_TV("one_ui_tv", "One UI TV", "Bold greeting header & 26dp dark squircles"),
    GRID_PRO("grid_pro", "Grid Pro", "Fast 4-column grid with category tabs")
}

enum class WallpaperTimeMode(val id: String, val label: String) {
    AUTO("auto", "Auto Clock"),
    MORNING("morning", "Morning · Sunny"),
    AFTERNOON("afternoon", "Afternoon · Bright"),
    EVENING("evening", "Evening · Dusk"),
    NIGHT("night", "Night · Dark")
}

enum class WallpaperWeather(val id: String, val label: String) {
    CLEAR("clear", "Clear"),
    RAIN("rain", "Raining")
}

enum class EffectiveDayPhase(val greeting: String, val label: String) {
    MORNING("Good Morning", "Sunny Morning"),
    AFTERNOON("Good Afternoon", "Bright Daylight"),
    EVENING("Good Evening", "Golden Dusk"),
    NIGHT("Good Night", "Dark Nighttime")
}

class TvAppRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("tvclean_launcher_prefs", Context.MODE_PRIVATE)

    fun loadInstalledTvApps(): List<TvAppItem> {
        val pm = context.packageManager
        val leanbackIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER)
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        val resolved = (pm.queryIntentActivities(leanbackIntent, PackageManager.MATCH_ALL) +
            pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL))
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName != context.packageName }

        return resolved.map { info ->
            val pkg = info.activityInfo.packageName
            val label = info.loadLabel(pm).toString()
            val group = when {
                pkg.contains("video", true) || pkg.contains("netflix", true) ||
                    pkg.contains("youtube", true) || pkg.contains("disney", true) ||
                    pkg.contains("hulu", true) || pkg.contains("plex", true) ||
                    pkg.contains("spotify", true) || pkg.contains("twitch", true) -> "Streaming"
                pkg.contains("settings", true) || pkg.contains("files", true) -> "Utilities"
                else -> "Apps"
            }
            TvAppItem(pkg, label, group)
        }.sortedBy { it.label.lowercase() }
    }

    fun getFavoritePackages(): Set<String> =
        prefs.getStringSet(KEY_FAVORITES, emptySet()) ?: emptySet()

    fun toggleFavorite(packageName: String): Set<String> {
        val next = getFavoritePackages().toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        prefs.edit().putStringSet(KEY_FAVORITES, next).apply()
        return next
    }

    fun getPreset(): LauncherPreset {
        val id = prefs.getString(KEY_PRESET, LauncherPreset.APPLE_TV.id)
        return LauncherPreset.entries.firstOrNull { it.id == id } ?: LauncherPreset.APPLE_TV
    }

    fun setPreset(preset: LauncherPreset) {
        prefs.edit().putString(KEY_PRESET, preset.id).apply()
    }

    fun getTimeMode(): WallpaperTimeMode {
        val id = prefs.getString(KEY_TIME_MODE, WallpaperTimeMode.AUTO.id)
        return WallpaperTimeMode.entries.firstOrNull { it.id == id } ?: WallpaperTimeMode.AUTO
    }

    fun setTimeMode(mode: WallpaperTimeMode) {
        prefs.edit().putString(KEY_TIME_MODE, mode.id).apply()
    }

    fun getWeather(): WallpaperWeather {
        val id = prefs.getString(KEY_WEATHER, WallpaperWeather.CLEAR.id)
        return WallpaperWeather.entries.firstOrNull { it.id == id } ?: WallpaperWeather.CLEAR
    }

    fun setWeather(weather: WallpaperWeather) {
        prefs.edit().putString(KEY_WEATHER, weather.id).apply()
    }

    fun resolveEffectivePhase(mode: WallpaperTimeMode, hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): EffectiveDayPhase {
        return when (mode) {
            WallpaperTimeMode.MORNING -> EffectiveDayPhase.MORNING
            WallpaperTimeMode.AFTERNOON -> EffectiveDayPhase.AFTERNOON
            WallpaperTimeMode.EVENING -> EffectiveDayPhase.EVENING
            WallpaperTimeMode.NIGHT -> EffectiveDayPhase.NIGHT
            WallpaperTimeMode.AUTO -> when (hourOfDay) {
                in 5..11 -> EffectiveDayPhase.MORNING
                in 12..16 -> EffectiveDayPhase.AFTERNOON
                in 17..19 -> EffectiveDayPhase.EVENING
                else -> EffectiveDayPhase.NIGHT
            }
        }
    }

    fun applyRemoteOverrides(presetId: String?, timeModeId: String?, weatherId: String?) {
        val editor = prefs.edit()
        LauncherPreset.entries.firstOrNull { it.id == presetId }?.let { editor.putString(KEY_PRESET, it.id) }
        WallpaperTimeMode.entries.firstOrNull { it.id == timeModeId }?.let { editor.putString(KEY_TIME_MODE, it.id) }
        WallpaperWeather.entries.firstOrNull { it.id == weatherId }?.let { editor.putString(KEY_WEATHER, it.id) }
        editor.apply()
    }

    fun launchApp(packageName: String): Boolean {
        val pm = context.packageManager
        val directIntent = pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)

        val resolvedIntent = directIntent ?: run {
            val mainIntent = Intent(Intent.ACTION_MAIN).setPackage(packageName)
            val match = pm.queryIntentActivities(mainIntent, PackageManager.MATCH_ALL).firstOrNull()
            match?.let {
                Intent.makeMainActivity(ComponentName(packageName, it.activityInfo.name))
            }
        } ?: return false

        return try {
            resolvedIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            context.startActivity(resolvedIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openTvSettings() {
        val intent = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    companion object {
        private const val KEY_FAVORITES = "favorite_packages"
        private const val KEY_PRESET = "launcher_preset"
        private const val KEY_TIME_MODE = "wallpaper_time_mode"
        private const val KEY_WEATHER = "wallpaper_weather"
    }
}
