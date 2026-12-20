package com.opensab.app.ui.rides

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/** The wall clock, ticking every [periodMillis] while composed: the chip's elapsed time. */
@Composable
fun rememberTickingMillis(periodMillis: Long = 15_000): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(periodMillis) {
        while (true) {
            now = System.currentTimeMillis()
            delay(periodMillis)
        }
    }
    return now
}
