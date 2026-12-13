package com.navadeep.kanso.tv.launcher.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.IconButtonDefaults
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.navadeep.kanso.tv.launcher.data.LauncherPrefs
import com.navadeep.kanso.tv.ui.theme.KansoColors
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private data class ClockText(val time: String, val meridiem: String?, val date: String)

/** The time, large and quiet, with the date as one line under it; customize and settings on the right. */
@Composable
fun ClockHeader(
    locked: Boolean = false,
    onOpenCustomize: () -> Unit,
    onOpenSettings: () -> Unit,
    onDialCaregiver: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    /** The wallpaper's title and credit, shown under the date while [captionAlpha] > 0. */
    caption: String? = null,
    captionAlpha: () -> Float = { 0f },
) {
    val context = LocalContext.current
    val clock by produceState(clockText(DateFormat.is24HourFormat(context))) {
        while (true) {
            value = clockText(DateFormat.is24HourFormat(context))
            delay(1_000L - System.currentTimeMillis() % 1_000L)
        }
    }

    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
        // Weighted, so a long caption wraps instead of taking the buttons' width: unweighted, the
        // column was measured first at its full width and squeezed Customize and pushed Settings off.
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    clock.time,
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontSize = 46.sp,
                        fontWeight = FontWeight.Light,
                    ),
                    color = KansoColors.OnSurface,
                )
                clock.meridiem?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleMedium,
                        color = KansoColors.OnSurface.copy(alpha = 0.7f),
                        modifier = Modifier.padding(start = 6.dp, bottom = 9.dp),
                    )
                }
            }
            Text(
                clock.date,
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp),
                color = KansoColors.OnSurface.copy(alpha = 0.7f),
            )
            caption?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodyMedium,
                    color = KansoColors.OnSurface.copy(alpha = 0.5f),
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .graphicsLayer { alpha = captionAlpha() },
                )
            }
            if (locked) {
                Text(
                    "Caregiver lock on",
                    style = MaterialTheme.typography.labelLarge,
                    color = KansoColors.Accent,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
        if (onDialCaregiver != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                HeaderButton(Icons.Outlined.Call, "Call caregiver", onDialCaregiver)
                Text(
                    "Call",
                    style = MaterialTheme.typography.titleMedium,
                    color = KansoColors.OnSurface,
                    modifier = Modifier.padding(start = 8.dp),
                )
            }
            Spacer(Modifier.width(16.dp))
        }
        HeaderButton(Icons.Outlined.Tune, "Customize", onOpenCustomize)
        Spacer(Modifier.width(12.dp))
        HeaderButton(Icons.Outlined.Settings, "Settings", onOpenSettings)
    }
}

@Composable
private fun HeaderButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(
        onClick = withClickSound(onClick),
        modifier = Modifier
            .navigationSound()
            .size(56.dp),
        colors = IconButtonDefaults.colors(
            containerColor = Color.Black.copy(alpha = 0.18f),
            contentColor = KansoColors.OnSurface.copy(alpha = 0.8f),
            focusedContainerColor = KansoColors.OnSurface,
            focusedContentColor = KansoColors.Background,
        ),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(22.dp))
    }
}

private fun clockText(is24Hour: Boolean): ClockText {
    val now = LocalDateTime.now()
    return ClockText(
        time = now.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm")),
        meridiem = if (is24Hour) null else now.format(DateTimeFormatter.ofPattern("a")).uppercase(),
        date = now.format(DateTimeFormatter.ofPattern("EEEE, d MMMM")),
    )
}
