package dev.kipkit.launcher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.kipkit.launcher.R

private val BUTTON_SHAPE = RoundedCornerShape(Corners.control)

/** The one filled button of a screen: the thing to do next. */
@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = BUTTON_SHAPE,
        contentPadding = PaddingValues(horizontal = Space.l, vertical = 12.dp),
        colors =
            ButtonDefaults.buttonColors(
                containerColor = kipkit.primary,
                contentColor = kipkit.onPrimary,
                disabledContainerColor = kipkit.surfaceHigh,
                disabledContentColor = kipkit.muted,
            ),
        modifier = modifier.heightIn(min = Space.button),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Box(Modifier.size(Space.s))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** A calmer button next to the primary one. */
@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    isDanger: Boolean = false,
) {
    val tone = if (isDanger) kipkit.danger else kipkit.primary
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        shape = BUTTON_SHAPE,
        border = BorderStroke(1.5.dp, if (isDanger) tone else kipkit.line),
        contentPadding = PaddingValues(horizontal = Space.l, vertical = 12.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = tone, disabledContentColor = kipkit.muted),
        modifier = modifier.heightIn(min = Space.button),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Box(Modifier.size(Space.s))
        }
        Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
    }
}

/** A square outlined button with only a picture: for the second action of a bar that must not wrap at a large font. */
@Composable
fun SecondaryIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    OutlinedButton(
        onClick = onClick,
        shape = BUTTON_SHAPE,
        border = BorderStroke(1.5.dp, kipkit.line),
        contentPadding = PaddingValues(0.dp),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = kipkit.primary),
        modifier = modifier.size(Space.button),
    ) { Icon(icon, contentDescription = contentDescription, modifier = Modifier.size(22.dp)) }
}

/** A text-only action with a 48 dp target. */
@Composable
fun QuietButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = Space.touch),
        colors = ButtonDefaults.textButtonColors(contentColor = kipkit.primary),
    ) { Text(text, style = MaterialTheme.typography.labelLarge) }
}

/** Top bar of the inner screens: a back arrow, a title, and optional actions on the right. */
@Composable
fun ScreenBar(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = Space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack, modifier = Modifier.size(Space.touch)) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = kipkit.ink)
        }
        Text(
            title,
            style = MaterialTheme.typography.titleLarge,
            color = kipkit.ink,
            maxLines = 1,
            modifier = Modifier.weight(1f).padding(horizontal = Space.s),
        )
        actions()
    }
}

/** A rounded surface that holds one group of related things. */
@Composable
fun Card(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Box(
        modifier =
            modifier
                .clip(RoundedCornerShape(Corners.card))
                .background(kipkit.surface),
    ) { content() }
}

/** Small round chip with an icon inside; marks each permission and domain line. */
@Composable
fun IconChip(
    icon: ImageVector?,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    content: (@Composable () -> Unit)? = null,
) {
    Box(
        modifier = modifier.size(size).clip(RoundedCornerShape(Corners.chip)).background(kipkit.primaryTint),
        contentAlignment = Alignment.Center,
    ) {
        if (icon != null) Icon(icon, contentDescription = null, tint = kipkit.onPrimaryTint, modifier = Modifier.size(size / 2))
        content?.invoke()
    }
}

/** A simple globe, drawn: the Material core set has none. */
@Composable
fun GlobeIcon(
    modifier: Modifier = Modifier,
    tint: Color = kipkit.onPrimaryTint,
) {
    Canvas(modifier = modifier.size(20.dp).semantics { contentDescription = "" }) {
        val stroke = Stroke(width = size.minDimension / 11f, cap = StrokeCap.Round)
        val radius = size.minDimension / 2f - stroke.width
        val centre = Offset(size.width / 2f, size.height / 2f)
        drawCircle(tint, radius, centre, style = stroke)
        drawLine(tint, Offset(centre.x - radius, centre.y), Offset(centre.x + radius, centre.y), stroke.width, StrokeCap.Round)
        drawOval(
            tint,
            topLeft = Offset(centre.x - radius * 0.42f, centre.y - radius),
            size =
                androidx.compose.ui.geometry
                    .Size(radius * 0.84f, radius * 2f),
            style = stroke,
        )
    }
}

/** Selectable chip (filter, sort). */
@Composable
fun FilterPill(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .heightIn(min = Space.touch)
                .clip(CircleShape)
                .background(if (isSelected) kipkit.primary else kipkit.surface)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = Space.m),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = if (isSelected) kipkit.onPrimary else kipkit.ink,
        )
    }
}

/** The system bars are drawn edge to edge; screens that have no scaffold keep their content clear of them. */
@Composable
fun ScreenColumn(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = modifier.background(kipkit.background).windowInsetsPadding(WindowInsets.safeDrawing),
        verticalArrangement = Arrangement.Top,
    ) { content() }
}
