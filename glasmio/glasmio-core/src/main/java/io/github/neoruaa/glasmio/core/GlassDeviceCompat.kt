package io.github.neoruaa.glasmio.core

import android.os.Build

// Mi 11 uses independent mip effects instead of the atlas that previously rendered black.
val nativeGlassAtlasUnsupported: Boolean = run {
    val maker = Build.MANUFACTURER.orEmpty()
    val xiaomi = maker.equals("Xiaomi", ignoreCase = true) ||
        maker.equals("Redmi", ignoreCase = true) ||
        maker.equals("POCO", ignoreCase = true)
    val device = Build.DEVICE.orEmpty()
    val model = Build.MODEL.orEmpty()
    val mi11 = device.equals("venus", ignoreCase = true) ||
        model.equals("M2011K2C", ignoreCase = true) ||
        model.equals("M2011K2G", ignoreCase = true)
    xiaomi && mi11 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
}

// Keep the legacy opaque fallback until the independent path is verified on older systems.
val nativeControlLensUnsupported: Boolean = nativeGlassAtlasUnsupported && Build.VERSION.SDK_INT < 37
