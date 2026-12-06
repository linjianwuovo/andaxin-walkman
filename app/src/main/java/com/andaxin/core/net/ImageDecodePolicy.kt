package com.andaxin.core.net

internal data class ImageDecodeKey(val url: String, val widthPx: Int = 0, val heightPx: Int = 0)

/** Largest power-of-two sample that still covers both dimensions of a Crop slot. */
internal fun imageDecodeSampleSize(width: Int, height: Int, targetWidth: Int, targetHeight: Int): Int {
    if (width <= 0 || height <= 0 || targetWidth <= 0 || targetHeight <= 0) return 1
    var sample = 1
    while (sample <= Int.MAX_VALUE / 2) {
        val next = sample * 2
        if (width / next < targetWidth || height / next < targetHeight) break
        sample = next
    }
    return sample
}
