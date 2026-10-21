package com.ivy.creditcards.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import android.os.PersistableBundle
import android.widget.Toast
import androidx.annotation.StringRes

/** `ClipDescription.EXTRA_IS_SENSITIVE` (an API 33 constant; harmless as a plain extra below). */
private const val ExtraIsSensitive = "android.content.extra.IS_SENSITIVE"

/**
 * Puts [text] on the clipboard flagged as sensitive, so Android 13+ keeps it out of the
 * clipboard preview, and confirms with [confirmation] as a toast on older versions (Android 13+
 * shows its own "Copied" bubble).
 */
fun Context.copySensitiveText(label: String, text: String, @StringRes confirmation: Int) {
    val clipboard = getSystemService(ClipboardManager::class.java) ?: return
    val clip = ClipData.newPlainText(label, text)
    clip.description.extras = PersistableBundle().apply { putBoolean(ExtraIsSensitive, true) }
    clipboard.setPrimaryClip(clip)
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        Toast.makeText(this, confirmation, Toast.LENGTH_SHORT).show()
    }
}
