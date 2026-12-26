package dev.oneapp.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** The four places, always at the bottom, with the route each one opens. */
enum class Tab(val label: String, val home: Route) {
    TODAY("Today", Route.Today), PROJECTS("Projects", Route.Projects), FOLLOWING("Following", Route.Following), NOTES("Notes", Route.Notes),
}

/** The place a route belongs to, so its tab stays lit. What Box or a notification opens lights Today. */
fun Route.tab(): Tab = when (this) {
    Route.Projects, is Route.ProjectOf, is Route.GoalOf -> Tab.PROJECTS
    Route.Following, is Route.TopicOf, is Route.SourceOf, is Route.Findings, Route.Opportunities, Route.AddMany -> Tab.FOLLOWING
    Route.Notes, is Route.NoteOf -> Tab.NOTES
    else -> Tab.TODAY
}

/**
 * The frame of every screen: the screen, then the Box above the places, then the four places.
 * box is the Box part; it and the places are hidden in the first start, and the box on its own screen and while I read a note. While I type, the keyboard takes the places' room.
 * The place names stop growing at 130% text; nothing else does.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable fun Shell(route: Route, go: (Route) -> Unit, box: @Composable () -> Unit, content: @Composable () -> Unit) {
    val typing = WindowInsets.isImeVisible
    Column(Modifier.fillMaxSize().background(Look.colors.bg).statusBarsPadding().imePadding()) {
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
        if (route !is Route.FirstStart && route !is Route.BoxScreen && route !is Route.NoteOf) Row(
            Modifier.fillMaxWidth().padding(horizontal = Look.space.side, vertical = Look.space.s), verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) { box() }
            if (route !is Route.LogStatus) SettingsButton { go(Route.LogStatus()) }
        }
        if (!typing && route !is Route.FirstStart) Places(route.tab(), go)
    }
}

/** The way into Settings, beside the box on every screen. */
@Composable private fun SettingsButton(onTap: () -> Unit) {
    Box(
        Modifier.padding(start = Look.space.s).size(Look.space.touch).clip(CircleShape).clickable(role = Role.Button, onClick = onTap)
            .semantics { contentDescription = "Settings" },
        contentAlignment = Alignment.Center,
    ) {
        val color = Look.colors.inkMuted
        Canvas(Modifier.size(24.dp)) {
            val u = size.width / 24f
            val gear = Path()
            for (i in 0 until 32) {
                // Eight teeth of four corners each: up, along the top, down, along the bottom.
                val far = if (i % 4 < 2) 9.8f else 7.2f
                val a = (i + if (i % 4 < 2) (if (i % 4 == 0) 0.25f else -0.25f) else 0f) * PI / 16
                val x = (12f + far * cos(a).toFloat()) * u
                val y = (12f + far * sin(a).toFloat()) * u
                if (i == 0) gear.moveTo(x, y) else gear.lineTo(x, y)
            }
            gear.close()
            drawPath(gear, color, style = Stroke(width = 1.7f * u, join = StrokeJoin.Round))
            drawCircle(color, radius = 3f * u, center = Offset(12f * u, 12f * u), style = Stroke(width = 1.7f * u))
        }
    }
}

/** Today · Projects · Following · Notes. No counts, no dots. The current one has a pill round its icon and a darker name. */
@Composable fun Places(current: Tab, go: (Route) -> Unit) {
    Column(Modifier.fillMaxWidth().background(Look.colors.bg)) {
        HorizontalDivider(color = Look.colors.divider)
        Row(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = Look.space.s), horizontalArrangement = Arrangement.SpaceEvenly) {
            Tab.entries.forEach { tab -> PlaceTab(tab, selected = tab == current) { go(tab.home) } }
        }
    }
}

@Composable private fun RowScope.PlaceTab(tab: Tab, selected: Boolean, onTap: () -> Unit) {
    val on = selected
    Column(
        Modifier.weight(1f).heightIn(min = Look.space.row).clickable(role = Role.Tab, onClick = onTap)
            .semantics { this.selected = on }.padding(vertical = Look.space.s),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(Look.space.xs),
    ) {
        Box(Modifier.width(56.dp).height(28.dp).clip(RoundedCornerShape(CornerSize(14.dp))).background(if (on) Look.colors.surfaceAlt else Color.Transparent), contentAlignment = Alignment.Center) {
            PlaceIcon(tab, if (on) Look.colors.ink else Look.colors.inkMuted)
        }
        // The names stop growing at 130%; the rest of the screen follows the phone's full size.
        val density = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(density.density, min(density.fontScale, 1.3f))) {
            Text(tab.label, style = if (on) Look.type.label else Look.type.caption, color = if (on) Look.colors.ink else Look.colors.inkMuted)
        }
    }
}

/** The four icons as plain strokes, drawn on a 24-unit grid: a sun, a folder, a feed, a page. */
@Composable private fun PlaceIcon(tab: Tab, color: Color) = Canvas(Modifier.size(22.dp)) {
    val u = size.width / 24f
    fun at(x: Float, y: Float) = Offset(x * u, y * u)
    val line = Stroke(width = 1.9f * u, cap = StrokeCap.Round)
    when (tab) {
        Tab.TODAY -> {
            drawCircle(color, radius = 4f * u, center = at(12f, 12f), style = line)
            for (i in 0 until 8) {
                val a = i * PI / 4
                val (c, s) = cos(a).toFloat() to sin(a).toFloat()
                drawLine(color, at(12f + 6.5f * c, 12f + 6.5f * s), at(12f + 9.5f * c, 12f + 9.5f * s), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
            }
        }
        Tab.PROJECTS -> drawPath(
            Path().apply { moveTo(3f * u, 19f * u); lineTo(3f * u, 6f * u); lineTo(9f * u, 6f * u); lineTo(11f * u, 8.5f * u); lineTo(21f * u, 8.5f * u); lineTo(21f * u, 19f * u); close() },
            color, style = line,
        )
        Tab.FOLLOWING -> {
            drawCircle(color, radius = 1.9f * u, center = at(5f, 19f))
            drawArc(color, startAngle = 270f, sweepAngle = 90f, useCenter = false, topLeft = at(-3f, 11f), size = Size(16f * u, 16f * u), style = line)
            drawArc(color, startAngle = 270f, sweepAngle = 90f, useCenter = false, topLeft = at(-9f, 5f), size = Size(28f * u, 28f * u), style = line)
        }
        Tab.NOTES -> {
            drawRoundRect(color, topLeft = at(5f, 3f), size = Size(14f * u, 18f * u), cornerRadius = CornerRadius(2f * u), style = line)
            drawLine(color, at(8f, 8f), at(16f, 8f), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
            drawLine(color, at(8f, 12f), at(16f, 12f), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
            drawLine(color, at(8f, 16f), at(13f, 16f), strokeWidth = 1.9f * u, cap = StrokeCap.Round)
        }
    }
}
