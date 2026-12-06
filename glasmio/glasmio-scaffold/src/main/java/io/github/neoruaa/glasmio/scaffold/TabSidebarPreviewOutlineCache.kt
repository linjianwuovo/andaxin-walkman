package io.github.neoruaa.glasmio.scaffold

import androidx.compose.ui.unit.LayoutDirection

/** Intrinsic geometry only; each portal keeps its own translated clipping path. */
internal data class TabSidebarPreviewOutlineKey(
    val width: Float,
    val height: Float,
    val cornerRadius: Float,
    val density: Float,
    val fontScale: Float,
    val direction: LayoutDirection,
)

/** Host-owned, one-entry cache shared by the two live content previews. */
internal class TabSidebarPreviewOutlineCache<T : Any> {
    private var key: TabSidebarPreviewOutlineKey? = null
    private var value: T? = null

    fun getOrCreate(key: TabSidebarPreviewOutlineKey, create: () -> T): T {
        val cached = value
        if (this.key == key && cached != null) return cached
        val next = create()
        this.key = key
        value = next
        return next
    }
}
