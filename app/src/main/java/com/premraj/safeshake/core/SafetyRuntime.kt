package com.premraj.safeshake.core

import kotlinx.coroutines.flow.MutableStateFlow

/** Ephemeral service feedback: never persists an armed flag or sensitive emergency data. */
object SafetyRuntime {
    val message = MutableStateFlow("")
}
