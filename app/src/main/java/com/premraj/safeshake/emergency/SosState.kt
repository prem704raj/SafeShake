package com.premraj.safeshake.emergency

enum class SosState {
    IDLE,
    COUNTDOWN,
    ACTIVE;

    companion object {
        fun fromStoredValue(value: String?): SosState = entries.firstOrNull { it.name == value } ?: IDLE
    }
}
