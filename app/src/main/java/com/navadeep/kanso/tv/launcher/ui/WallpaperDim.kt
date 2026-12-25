package com.navadeep.kanso.tv.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import com.navadeep.kanso.tv.ui.theme.Motion

/**
 * A black layer over the wallpaper that eases to [dim] (0 = none). Drawn only while it's visible,
 * so it costs nothing on the home view.
 */
@Composable
fun WallpaperDim(dim: () -> Float, modifier: Modifier = Modifier) {
    val alpha = animateFloatAsState(dim(), Motion.fade, label = "wallpaperDim")
    Box(
        modifier
            .fillMaxSize()
            .drawBehind {
                if (alpha.value > 0f) drawRect(Color.Black.copy(alpha = alpha.value))
            },
    )
}
