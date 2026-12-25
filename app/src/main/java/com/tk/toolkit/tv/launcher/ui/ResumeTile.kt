package com.tk.toolkit.tv.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.tk.toolkit.tv.launcher.data.LauncherApp
import com.tk.toolkit.tv.launcher.data.ResumableMedia
import com.tk.toolkit.tv.ui.theme.ToolkitColors

private val TileShape = RoundedCornerShape(14.dp)

/** Carries on playing [media]. */
@Composable
fun ResumeTile(
    media: ResumableMedia,
    app: LauncherApp?,
    dimmed: Boolean,
    focusRequester: FocusRequester,
    onFocused: () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var focused by remember { mutableStateOf(false) }
    val glow = remember(app?.accent) { app?.let { glowColor(it.accent) } ?: ToolkitColors.Accent }
    val glowAlpha by animateFloatAsState(if (focused && !dimmed) 1f else 0f, label = "glow")
    val tileAlpha by animateFloatAsState(if (dimmed) 0.35f else 1f, label = "dim")

    Box(modifier.alpha(tileAlpha).accentGlow(glow, glowAlpha)) {
        Card(
            onClick = onClick,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .focusRequester(focusRequester)
                .onFocusChanged {
                    focused = it.isFocused
                    if (it.isFocused) onFocused()
                },
            shape = CardDefaults.shape(TileShape),
            scale = CardDefaults.scale(focusedScale = 1.08f),
            border = CardDefaults.border(focusedBorder = Border.None),
            colors = CardDefaults.colors(containerColor = ToolkitColors.Surface),
        ) {
            Box(Modifier.fillMaxSize()) {
                AccentBackdrop(app?.accent ?: ToolkitColors.Accent)
                PlayBadge(Modifier.align(Alignment.TopStart).padding(10.dp))
                if (app != null) {
                    Image(
                        app.icon,
                        contentDescription = app.label,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .size(24.dp)
                            .clip(RoundedCornerShape(6.dp)),
                    )
                }
                Text(
                    media.title ?: app?.label ?: "Resume",
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontSize = 14.sp,
                        lineHeight = 17.sp,
                        letterSpacing = 0.sp,
                    ),
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(horizontal = 10.dp, vertical = 9.dp),
                )
            }
        }
    }
}

/** The app's accent color, darker toward the bottom corner. */
@Composable
private fun AccentBackdrop(accent: Color) {
    val color = remember(accent) { backdropColor(accent) }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(color, lerp(color, Color.Black, 0.55f)))),
    )
}

@Composable
private fun PlayBadge(modifier: Modifier = Modifier) {
    Box(
        modifier.size(24.dp).background(Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, "Resume", tint = Color.Black, modifier = Modifier.size(17.dp))
    }
}

/**
 * The accent made richer, since averaging an icon with a lot of white washes its color out, then
 * darkened only as far as white text needs. Near-gray accents stay gray.
 */
private fun backdropColor(accent: Color): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(accent.toArgb(), hsv)
    if (hsv[1] > 0.25f) hsv[1] = hsv[1].coerceAtLeast(0.85f)
    var color = Color(android.graphics.Color.HSVToColor(hsv))
    while (color.luminance() > 0.16f) color = lerp(color, Color.Black, 0.08f)
    return color
}
