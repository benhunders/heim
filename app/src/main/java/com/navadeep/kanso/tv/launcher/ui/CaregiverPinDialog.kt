package com.navadeep.kanso.tv.launcher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.Border
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

// Same look as the side panels (Panel.kt).
private val PanelShape = RoundedCornerShape(24.dp)
private val PanelColor = Color(0xFF0E1118)
private const val ScrimDim = 0.6f

/**
 * Simple PIN gate for caregiver actions. Empty stored PIN = unlocked.
 * Caller decides what to do on success.
 *
 * Its own dialog window: a dimmed scrim over the home screen, a solid centered panel, Back
 * cancels, and D-pad focus stays inside.
 */
@Composable
fun CaregiverPinDialog(
    expectedPin: String,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
) {
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val fieldFocus = remember { FocusRequester() }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(ScrimDim) }
        LaunchedEffect(Unit) { fieldFocus.requestFocusWhenReady() }

        // Drawn in its own window, outside any Surface, so set the light content colour.
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.35f)),
                contentAlignment = Alignment.Center,
            ) {
                Column(
                    Modifier
                        .width(440.dp)
                        .clip(PanelShape)
                        .background(PanelColor)
                        .border(1.dp, Color.White.copy(alpha = 0.06f), PanelShape)
                        .padding(32.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text("Caregiver PIN", style = MaterialTheme.typography.titleLarge)
                    LabeledTextField(
                        value = entered,
                        onValueChange = {
                            entered = it.filter { c -> c.isDigit() }.take(6)
                            error = false
                        },
                        label = "PIN",
                        modifier = Modifier.focusRequester(fieldFocus),
                    )
                    if (error) Text("Wrong PIN", color = MaterialTheme.colorScheme.error)
                    Button(
                        onClick = {
                            if (expectedPin.isEmpty() || entered == expectedPin) onSuccess() else error = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        scale = ButtonDefaults.scale(focusedScale = 1.04f),
                        border = ButtonDefaults.border(focusedBorder = focusRing()),
                    ) { Text("Unlock") }
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.fillMaxWidth(),
                        scale = ButtonDefaults.scale(focusedScale = 1.04f),
                        border = ButtonDefaults.border(focusedBorder = focusRing()),
                    ) { Text("Cancel") }
                }
            }
        }
    }
}

/** White outline drawn around a focused button. */
@Composable
private fun focusRing(): Border = Border(
    border = androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface),
    shape = RoundedCornerShape(50),
)

/**
 * Single-line text input for the TV remote. tv-material has no TextField, so this wraps
 * foundation's BasicTextField with the label above it and a border that brightens on focus.
 */
@Composable
internal fun LabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.NumberPassword,
) {
    val color = LocalContentColor.current
    val focusManager = LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, label = "fieldScale")
    val shape = RoundedCornerShape(8.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = color.copy(alpha = 0.7f))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = color),
            cursorBrush = SolidColor(color),
            keyboardOptions = KeyboardOptions(keyboardType = keyboardType, imeAction = ImeAction.Done),
            // The keyboard's check mark moves on to the next control (Unlock, Save).
            keyboardActions = KeyboardActions(onDone = { focusManager.moveFocus(FocusDirection.Down) }),
            modifier = modifier
                .fillMaxWidth()
                // A text field takes the D-pad's Up/Down for itself, so the remote can't leave it
                // (only Tab did). Hand them to the focus search instead.
                .onPreviewKeyEvent { event ->
                    val direction = when (event.key) {
                        Key.DirectionDown -> FocusDirection.Down
                        Key.DirectionUp -> FocusDirection.Up
                        else -> return@onPreviewKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) focusManager.moveFocus(direction) else true
                }
                .onFocusChanged { focused = it.isFocused }
                .graphicsLayer {
                    scaleX = scale
                    scaleY = scale
                }
                .clip(shape)
                .background(if (focused) color.copy(alpha = 0.14f) else Color.Transparent)
                .border(
                    width = if (focused) 3.dp else 1.dp,
                    color = if (focused) color else color.copy(alpha = 0.4f),
                    shape = shape,
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
