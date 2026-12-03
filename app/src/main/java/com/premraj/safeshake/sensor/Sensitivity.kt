package com.premraj.safeshake.sensor

enum class Sensitivity(
    val displayName: String,
    val thresholdMps2: Float,
) {
    LOW("Low", 9.2f),
    NORMAL("Normal", 7.5f),
    HIGH("High", 6.2f);

    companion object {
        fun fromStoredValue(value: String?): Sensitivity =
            entries.firstOrNull { it.name == value } ?: NORMAL
    }
}
