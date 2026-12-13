package com.navadeep.kanso.tv.launcher.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Button
import androidx.tv.material3.OutlinedButton
import androidx.tv.material3.Text
import androidx.tv.material3.TextField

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
        TextField(
            value = entered,
            onValueChange = {
                entered = it.filter { c -> c.isDigit() }.take(6)
                error = false
            },
            label = { Text("PIN") },
        )
        if (error) Text("Wrong PIN")
        Button(onClick = {
            if (expectedPin.isEmpty() || entered == expectedPin) onSuccess() else error = true
        }) { Text("Unlock") }
        OutlinedButton(onClick = onDismiss) { Text("Cancel") }
    }
}
