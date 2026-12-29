package com.example.service

import android.content.Context
import android.content.Intent

/** Signals the accessibility service to hide the legacy overlay while this IME is visible. */
object ImeVisibility {
    const val ACTION_IME_VISIBILITY = "com.example.action.IME_VISIBILITY"

    @Volatile
    var isVisible: Boolean = false
        private set

    fun setVisible(context: Context, visible: Boolean) {
        isVisible = visible
        context.sendBroadcast(
            Intent(ACTION_IME_VISIBILITY)
                .setPackage(context.packageName)
                .putExtra("visible", visible),
        )
    }
}
