package com.superandroid.core.designsystem.feedback

import android.content.Context
import android.widget.Toast
import androidx.annotation.StringRes
import java.lang.ref.WeakReference

/**
 * Centralized transient feedback helper that cancels any active toast before showing the next one,
 * preventing queued or duplicate announcements across feature screens.
 */
object AppFeedback {
    private var activeToast: WeakReference<Toast>? = null

    fun showToast(
        context: Context,
        message: String,
        duration: Int = Toast.LENGTH_SHORT,
    ) {
        activeToast?.get()?.cancel()
        val toast = Toast.makeText(context.applicationContext, message, duration)
        activeToast = WeakReference(toast)
        toast.show()
    }

    fun showToast(
        context: Context,
        @StringRes messageRes: Int,
        duration: Int = Toast.LENGTH_SHORT,
    ) {
        showToast(context, context.getString(messageRes), duration)
    }
}
