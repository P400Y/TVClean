package com.tvclean.launcher

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class TvLauncherActivity : ComponentActivity() {
    private lateinit var repo: TvAppRepository
    private var themeRevision = mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        repo = TvAppRepository(this)
        handleThemeIntent(intent)
        setContent {
            TvCleanLauncherHome(repo = repo, themeRevision = themeRevision.intValue)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleThemeIntent(intent)
    }

    private fun handleThemeIntent(intent: Intent?) {
        if (intent == null) return
        val preset = intent.getStringExtra("preset")
        val timeMode = intent.getStringExtra("time_mode")
        val weather = intent.getStringExtra("weather")
        if (preset != null || timeMode != null || weather != null) {
            repo.applyRemoteOverrides(preset, timeMode, weather)
            themeRevision.intValue += 1
        }
    }
}

@Composable
fun TvCleanLauncherHome(repo: TvAppRepository, themeRevision: Int) {
    var apps by remember { mutableStateOf(repo.loadInstalledTvApps()) }
    var favorites by remember { mutableStateOf(repo.getFavoritePackages()) }
    var preset by remember(themeRevision) { mutableStateOf(repo.getPreset()) }
    var timeMode by remember(themeRevision) { mutableStateOf(repo.getTimeMode()) }
    var weather by remember(themeRevision) { mutableStateOf(repo.getWeather()) }
    var focusedApp by remember { mutableStateOf<TvAppItem?>(apps.firstOrNull()) }
    var launchNotice by remember { mutableStateOf<String?>(null) }
    var activeFilter by remember { mutableStateOf("All") }
    var timeText by remember { mutableStateOf("") }
    var currentHour by remember { mutableIntStateOf(Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) }

    LaunchedEffect(Unit) {
        val fmt = SimpleDateFormat("HH:mm", Locale.getDefault())
        while (true) {
            timeText = fmt.format(Date())
            currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
            apps = repo.loadInstalledTvApps()
            delay(15_000)
        }
    }

    val effectivePhase = repo.resolveEffectivePhase(timeMode, currentHour)
    val favoriteApps = apps.filter { favorites.contains(it.packageName) }
    val streamingApps = apps.filter { it.categoryGroup == "Streaming" }
    val otherApps = apps.filter { it.categoryGroup != "Streaming" }

    val openTvApp: (TvAppItem) -> Unit = { app ->
        val opened = repo.launchApp(app.packageName)
        launchNotice = if (opened) null else "Unable to launch ${app.label} (${app.packageName})"
    }

    Box(modifier = Modifier.fillMaxSize()) {
        DynamicWeatherWallpaper(phase = effectivePhase, weather = weather)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 44.dp, vertical = 28.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp)
        ) {
            // Top bar: Preset branding, weather/time indicator, and quick theme/settings pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (preset == LauncherPreset.ONE_UI_TV) effectivePhase.greeting else "TVClean",
                        color = Color(0xFFF8FAFC),
                        fontSize = if (preset == LauncherPreset.ONE_UI_TV) 28.sp else 24.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "${preset.label} · ${effectivePhase.label} · ${weather.label}",
                        color = Color(0xFFE2E8F0).copy(alpha = 0.82f),
                        fontSize = 13.sp
                    )
                }

                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = timeText,
                        color = Color(0xFFF8FAFC),
                        fontSize = 21.sp,
                        fontWeight = FontWeight.Medium
                    )
                    LauncherActionPill(
                        label = "UI: ${preset.label}",
                        onActivate = {
                            val next = LauncherPreset.entries[(LauncherPreset.entries.indexOf(preset) + 1) % LauncherPreset.entries.size]
                            repo.setPreset(next)
                            preset = next
                        }
                    )
                    LauncherActionPill(
                        label = "Sky: ${timeMode.label}",
                        onActivate = {
                            val next = WallpaperTimeMode.entries[(WallpaperTimeMode.entries.indexOf(timeMode) + 1) % WallpaperTimeMode.entries.size]
                            repo.setTimeMode(next)
                            timeMode = next
                        }
                    )
                    LauncherActionPill(
                        label = if (weather == WallpaperWeather.RAIN) "Weather: Rain" else "Weather: Clear",
                        onActivate = {
                            val next = if (weather == WallpaperWeather.CLEAR) WallpaperWeather.RAIN else WallpaperWeather.CLEAR
                            repo.setWeather(next)
                            weather = next
                        }
                    )
                    LauncherActionPill(
                        label = "TV Settings",
                        onActivate = { repo.openTvSettings() }
                    )
                }
            }

            launchNotice?.let { msg ->
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xCC7F1D1D),
                    border = BorderStroke(1.dp, Color(0xFFEF4444))
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }

            when (preset) {
                LauncherPreset.APPLE_TV -> {
                    // Centered tvOS-inspired showcase banner + frosted 16:9 tiles
                    val showcase = focusedApp ?: favoriteApps.firstOrNull() ?: apps.firstOrNull()
                    if (showcase != null) {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(136.dp)
                                .clickable { openTvApp(showcase) },
                            shape = RoundedCornerShape(24.dp),
                            color = Color(0x550F172A),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(horizontal = 28.dp, vertical = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "UP NEXT · ${showcase.categoryGroup.uppercase(Locale.getDefault())}",
                                        color = Color(0xFF93C5FD),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = showcase.label,
                                        color = Color.White,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = showcase.packageName,
                                        color = Color.White.copy(alpha = 0.72f),
                                        fontSize = 12.sp
                                    )
                                }
                                Button(
                                    onClick = { openTvApp(showcase) },
                                    shape = RoundedCornerShape(999.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                                ) {
                                    Text("Open App", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }

                    LazyColumn(verticalArrangement = Arrangement.spacedBy(22.dp)) {
                        if (favoriteApps.isNotEmpty()) {
                            item {
                                AppRowSection(
                                    title = "Favourites",
                                    apps = favoriteApps,
                                    favorites = favorites,
                                    preset = preset,
                                    onFocused = { focusedApp = it },
                                    onLaunch = openTvApp,
                                    onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                                )
                            }
                        }
                        if (streamingApps.isNotEmpty()) {
                            item {
                                AppRowSection(
                                    title = "Streaming & Media",
                                    apps = streamingApps,
                                    favorites = favorites,
                                    preset = preset,
                                    onFocused = { focusedApp = it },
                                    onLaunch = openTvApp,
                                    onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                                )
                            }
                        }
                        item {
                            AppRowSection(
                                title = "All Applications",
                                apps = otherApps.ifEmpty { apps },
                                favorites = favorites,
                                preset = preset,
                                onFocused = { focusedApp = it },
                                onLaunch = openTvApp,
                                onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                            )
                        }
                    }
                }

                LauncherPreset.MINIMAL_DOCK -> {
                    // Open dynamic sky view + sleek translucent dock pinned to bottom
                    Spacer(modifier = Modifier.weight(1f))
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = Color(0x70090D16),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f))
                    ) {
                        Column(
                            modifier = Modifier.padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (favoriteApps.isNotEmpty()) "Pinned Dock" else "Apps",
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium
                            )
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                                val dockApps = if (favoriteApps.isNotEmpty()) favoriteApps + apps.filterNot { favorites.contains(it.packageName) } else apps
                                items(dockApps, key = { it.packageName }) { app ->
                                    TvAppTile(
                                        app = app,
                                        isFavorite = favorites.contains(app.packageName),
                                        preset = preset,
                                        onFocused = { focusedApp = app },
                                        onLaunch = { openTvApp(app) },
                                        onToggleFavorite = { favorites = repo.toggleFavorite(app.packageName) }
                                    )
                                }
                            }
                        }
                    }
                }

                LauncherPreset.ONE_UI_TV -> {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        if (favoriteApps.isNotEmpty()) {
                            item {
                                AppRowSection(
                                    title = "Pinned Favourites",
                                    apps = favoriteApps,
                                    favorites = favorites,
                                    preset = preset,
                                    onFocused = { focusedApp = it },
                                    onLaunch = openTvApp,
                                    onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                                )
                            }
                        }
                        if (streamingApps.isNotEmpty()) {
                            item {
                                AppRowSection(
                                    title = "Entertainment",
                                    apps = streamingApps,
                                    favorites = favorites,
                                    preset = preset,
                                    onFocused = { focusedApp = it },
                                    onLaunch = openTvApp,
                                    onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                                )
                            }
                        }
                        item {
                            AppRowSection(
                                title = "Installed Apps",
                                apps = otherApps.ifEmpty { apps },
                                favorites = favorites,
                                preset = preset,
                                onFocused = { focusedApp = it },
                                onLaunch = openTvApp,
                                onToggleFavorite = { favorites = repo.toggleFavorite(it.packageName) }
                            )
                        }
                    }
                }

                LauncherPreset.GRID_PRO -> {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        listOf("All", "Favourites", "Streaming", "Apps").forEach { tab ->
                            val selected = activeFilter == tab
                            Button(
                                onClick = { activeFilter = tab },
                                shape = RoundedCornerShape(999.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (selected) Color(0xFF3B82F6) else Color(0x661E293B)
                                )
                            ) {
                                Text(tab, fontSize = 13.sp, color = Color.White)
                            }
                        }
                    }
                    val gridApps = when (activeFilter) {
                        "Favourites" -> favoriteApps
                        "Streaming" -> streamingApps
                        "Apps" -> otherApps
                        else -> apps
                    }
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        items(gridApps.chunked(4)) { rowApps ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                rowApps.forEach { app ->
                                    TvAppTile(
                                        app = app,
                                        isFavorite = favorites.contains(app.packageName),
                                        preset = preset,
                                        modifier = Modifier.weight(1f),
                                        onFocused = { focusedApp = app },
                                        onLaunch = { openTvApp(app) },
                                        onToggleFavorite = { favorites = repo.toggleFavorite(app.packageName) }
                                    )
                                }
                                repeat(4 - rowApps.size) {
                                    Spacer(modifier = Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicWeatherWallpaper(
    phase: EffectiveDayPhase,
    weather: WallpaperWeather
) {
    val isRaining = weather == WallpaperWeather.RAIN
    var frameNanos by remember { mutableLongStateOf(0L) }

    LaunchedEffect(isRaining, phase) {
        while (true) {
            withFrameNanos { nanos -> frameNanos = nanos }
            if (!isRaining && phase != EffectiveDayPhase.NIGHT) {
                delay(120)
            }
        }
    }

    val skyColors = when {
        phase == EffectiveDayPhase.MORNING && !isRaining -> listOf(
            Color(0xFF1D4ED8),
            Color(0xFF38BDF8),
            Color(0xFFFDE68A)
        )
        phase == EffectiveDayPhase.MORNING && isRaining -> listOf(
            Color(0xFF1E293B),
            Color(0xFF334155),
            Color(0xFF475569)
        )
        phase == EffectiveDayPhase.AFTERNOON && !isRaining -> listOf(
            Color(0xFF0F3D8A),
            Color(0xFF2563EB),
            Color(0xFF60A5FA)
        )
        phase == EffectiveDayPhase.AFTERNOON && isRaining -> listOf(
            Color(0xFF162032),
            Color(0xFF24344D),
            Color(0xFF3B4D66)
        )
        phase == EffectiveDayPhase.EVENING -> listOf(
            Color(0xFF17132E),
            Color(0xFF5B21B6),
            Color(0xFFEA580C)
        )
        else -> listOf(
            Color(0xFF03050A),
            Color(0xFF080E1E),
            Color(0xFF101935)
        )
    }

    val drops = remember {
        List(75) { idx ->
            floatArrayOf(
                ((idx * 137) % 1000) / 1000f,
                ((idx * 293) % 1000) / 1000f,
                0.55f + ((idx * 53) % 100) / 130f,
                16f + ((idx * 19) % 20)
            )
        }
    }

    val stars = remember {
        List(50) { idx ->
            floatArrayOf(
                ((idx * 197) % 1000) / 1000f,
                ((idx * 353) % 700) / 1000f,
                1.2f + ((idx * 7) % 3) * 0.7f
            )
        }
    }

    Canvas(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(skyColors))
    ) {
        val tSeconds = (frameNanos / 1_000_000_000.0).toFloat()

        // Sunny morning / daylight glow
        if (!isRaining && (phase == EffectiveDayPhase.MORNING || phase == EffectiveDayPhase.AFTERNOON)) {
            val sunCenter = Offset(size.width * 0.82f, size.height * 0.22f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(Color(0xFFFEF08A).copy(alpha = 0.75f), Color.Transparent),
                    center = sunCenter,
                    radius = size.minDimension * 0.45f
                ),
                center = sunCenter,
                radius = size.minDimension * 0.45f
            )
        }

        // Starry nighttime sky
        if (phase == EffectiveDayPhase.NIGHT && !isRaining) {
            stars.forEachIndexed { idx, star ->
                val twinkle = 0.45f + 0.45f * kotlin.math.sin(tSeconds * 1.4f + idx)
                drawCircle(
                    color = Color(0xFFE2E8F0).copy(alpha = twinkle),
                    radius = star[2],
                    center = Offset(star[0] * size.width, star[1] * size.height)
                )
            }
        }

        // Animated rain overlay
        if (isRaining) {
            drops.forEach { d ->
                val x = (d[0] * size.width + (tSeconds * 60f * d[2])) % size.width
                val y = ((d[1] + tSeconds * 0.85f * d[2]) % 1.0f) * size.height
                drawLine(
                    color = Color(0xFFBAE6FD).copy(alpha = 0.42f),
                    start = Offset(x, y),
                    end = Offset(x - 6f, y + d[3]),
                    strokeWidth = 2f,
                    cap = StrokeCap.Round
                )
            }
        }

        // Subtle bottom contrast scrim so TV app labels always maintain WCAG legibility
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(Color.Black.copy(alpha = 0.14f), Color.Black.copy(alpha = 0.56f))
            )
        )
    }
}

@Composable
private fun AppRowSection(
    title: String,
    apps: List<TvAppItem>,
    favorites: Set<String>,
    preset: LauncherPreset,
    onFocused: (TvAppItem) -> Unit,
    onLaunch: (TvAppItem) -> Unit,
    onToggleFavorite: (TvAppItem) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            text = title,
            color = Color(0xFFF8FAFC),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium
        )
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            contentPadding = PaddingValues(end = 24.dp)
        ) {
            items(apps, key = { it.packageName }) { app ->
                TvAppTile(
                    app = app,
                    isFavorite = favorites.contains(app.packageName),
                    preset = preset,
                    onFocused = { onFocused(app) },
                    onLaunch = { onLaunch(app) },
                    onToggleFavorite = { onToggleFavorite(app) }
                )
            }
        }
    }
}

@Composable
private fun TvAppTile(
    app: TvAppItem,
    isFavorite: Boolean,
    preset: LauncherPreset,
    modifier: Modifier = Modifier,
    onFocused: () -> Unit,
    onLaunch: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }

    val cornerRadius = when (preset) {
        LauncherPreset.APPLE_TV -> 20.dp
        LauncherPreset.MINIMAL_DOCK -> 22.dp
        LauncherPreset.ONE_UI_TV -> 26.dp
        LauncherPreset.GRID_PRO -> 14.dp
    }

    val tileColor = when {
        focused && preset == LauncherPreset.APPLE_TV -> Color(0xB81E293B)
        focused -> Color(0xCC171C26)
        preset == LauncherPreset.APPLE_TV -> Color(0x700F172A)
        else -> Color(0xA60B0E14)
    }

    Surface(
        modifier = modifier
            .width(216.dp)
            .height(128.dp)
            .onFocusChanged {
                focused = it.isFocused
                if (it.isFocused) onFocused()
            }
            .clickable { onLaunch() }
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyUp &&
                    (event.key == Key.Enter || event.key == Key.DirectionCenter)
                ) {
                    onLaunch()
                    true
                } else {
                    false
                }
            }
            .focusable(),
        shape = RoundedCornerShape(cornerRadius),
        color = tileColor,
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            if (focused) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.18f)
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    text = app.label,
                    color = Color(0xFFF8FAFC),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Text(
                    text = app.packageName,
                    color = Color(0xFFCBD5E1).copy(alpha = 0.72f),
                    fontSize = 11.sp,
                    maxLines = 1
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onLaunch,
                    shape = RoundedCornerShape(999.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF3B82F6))
                ) {
                    Text("Open", fontSize = 12.sp)
                }
                OutlinedButton(
                    onClick = onToggleFavorite,
                    shape = RoundedCornerShape(999.dp),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f))
                ) {
                    Text(if (isFavorite) "Pinned" else "Pin", color = Color(0xFFF8FAFC), fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun LauncherActionPill(
    label: String,
    onActivate: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    OutlinedButton(
        onClick = onActivate,
        shape = RoundedCornerShape(999.dp),
        modifier = Modifier.onFocusChanged { focused = it.isFocused },
        border = BorderStroke(
            if (focused) 2.dp else 1.dp,
            if (focused) Color(0xFF60A5FA) else Color.White.copy(alpha = 0.28f)
        )
    ) {
        Text(label, color = Color(0xFFF8FAFC), fontSize = 12.sp)
    }
}
