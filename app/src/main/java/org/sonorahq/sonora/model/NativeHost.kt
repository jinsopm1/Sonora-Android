package org.sonorahq.sonora.model

import android.content.Context

/**
 * Supplies Android's app context and writable directories to the official Rust core.
 * Must be called once before constructing Sonora.
 */
object NativeHost {
    @JvmStatic
    external fun attach(context: Context, files: String, caches: String)
}
