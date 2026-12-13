package com.navadeep.kanso.tv.launcher.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text

/**
 * Simple PIN gate for caregiver actions. Empty stored PIN = unlocked.
 * Caller decides what to do on success.
 */
@Composable
fun CaregiverPinDialog(
    expectedPin: String,
    onDismiss: () -> Unit,
    onSuccess: () -> Unit,
) {
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Caregiver PIN")
        LabeledTextField(
            value = entered,
            onValueChange = {
                entered = it.filter { c -> c.isDigit() }.take(6)
                error = false
            },
            label = "PIN",
        )
        if (error) Text("Wrong PIN")
        Button(onClick = {
            if (expectedPin.isEmpty() || entered == expectedPin) onSuccess() else error = true
        }) { Text("Unlock") }
        OutlinedButton(onClick = onDismiss) { Text("Cancel") }
    }
}

/**
 * Single-line text input for the TV remote. tv-material has no TextField, so this wraps
 * foundation's BasicTextField with the label above it and a border that brightens on focus.
 */
@Composable
internal fun LabeledTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
) {
    val color = LocalContentColor.current
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = color.copy(alpha = 0.7f))
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = color),
            cursorBrush = SolidColor(color),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused }
                .border(
                    width = if (focused) 2.dp else 1.dp,
                    color = if (focused) color else color.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(8.dp),
                )
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
    }
}
