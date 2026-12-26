package com.lumen.video.engine

enum class DecoderMode(val badge: String) {
    HARDWARE("HW"),
    SOFTWARE("SW");

    fun toggle(): DecoderMode = when (this) {
        HARDWARE -> SOFTWARE
        SOFTWARE -> HARDWARE
    }

    companion object {
        fun fromStored(value: String?): DecoderMode = when (value?.uppercase()) {
            "SW", "SOFTWARE" -> SOFTWARE
            else -> HARDWARE
        }
    }
}
