package com.blockshoot.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory

/** Side views of weapons, rendered by tools/build_assets.py. */
object Icons {
    private val cache = HashMap<String, Bitmap>()

    fun get(context: Context, name: String): Bitmap = cache.getOrPut(name) {
        context.assets.open("thumbs/$name.png").use { BitmapFactory.decodeStream(it) }
    }
}
