package dev.oneapp.app.ui.parts

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import dev.oneapp.app.ui.theme.Look

/**
 * The one tick box: a small rounded box, never filled. Ticked, its outline and check are ink.
 * onChange = null when the row around it is what is tapped. Otherwise it is as narrow as it is drawn, so it stands flush with the margin,
 * and Compose widens what can be tapped to 48 dp.
 */
@Composable fun Tick(checked: Boolean, modifier: Modifier = Modifier, onChange: ((Boolean) -> Unit)? = null) {
    val ink = Look.colors.ink
    val edge = if (checked) ink else Look.colors.inkMuted
    val taps = if (onChange == null) Modifier else Modifier.toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange)
    Box(modifier.then(taps).size(width = MARK, height = if (onChange == null) MARK else Look.space.touch), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(MARK)) {
            val w = STROKE.toPx()
            drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(CORNER.toPx()), style = Stroke(w))
            if (checked) check(ink)
        }
    }
}

/** The circle in front of a choice: a check on the right one, a dot on a wrong one I picked. The row around it is what is tapped. */
@Composable fun Choice(picked: Boolean, right: Boolean, modifier: Modifier = Modifier) {
    val ink = Look.colors.ink
    val edge = if (picked || right) ink else Look.colors.inkMuted
    Canvas(modifier.size(MARK)) {
        val w = STROKE.toPx()
        drawCircle(edge, radius = (size.minDimension - w) / 2, style = Stroke(w))
        if (right) check(ink) else if (picked) drawCircle(ink, radius = size.minDimension / 4)
    }
}

private fun DrawScope.check(color: Color) {
    val path = Path().apply {
        moveTo(size.width * 0.25f, size.height * 0.52f)
        lineTo(size.width * 0.43f, size.height * 0.68f)
        lineTo(size.width * 0.75f, size.height * 0.34f)
    }
    drawPath(path, color, style = Stroke(STROKE.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private val MARK = 22.dp
private val STROKE = 2.dp
private val CORNER = 5.dp
