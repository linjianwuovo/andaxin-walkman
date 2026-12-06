package io.github.neoruaa.glasmio.glass

internal data class NativeTabGaussianKey(
    val baseWidth: Int,
    val baseHeight: Int,
    val blurredWidth: Int,
    val blurredHeight: Int,
    val sigma: Float,
    val blurScale: Float,
    val managed: Boolean,
    val planeOnly: Boolean,
    val fusedExtract: Boolean,
    val program: String,
)

/** One immutable H/V pair per scope; never retains source pixels or a mutable shader. */
internal class NativeTabGaussianCache<T : Any> {
    private var key: NativeTabGaussianKey? = null
    private var value: T? = null

    fun obtain(key: NativeTabGaussianKey, create: () -> T): T {
        value?.let { if (this.key == key) return it }
        return create().also {
            this.key = key
            value = it
        }
    }
}
