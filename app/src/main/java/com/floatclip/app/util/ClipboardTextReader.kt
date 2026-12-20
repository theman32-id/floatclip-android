package com.floatclip.app.util

import android.content.ClipDescription
import android.content.ClipboardManager
import android.content.Context

/**
 * Reads only plain/HTML text from the clipboard.
 *
 * Deliberately avoids ClipData.Item.coerceToText(): for URI or intent clips it
 * can try to resolve content the app has no permission for and throw. FloatClip
 * is a text clipboard, so non-text clips are simply ignored.
 */
object ClipboardTextReader {

    fun readText(context: Context): String? {
        return runCatching {
            val clipboard = context.getSystemService(ClipboardManager::class.java)
                ?: return null
            val clip = clipboard.primaryClip ?: return null
            if (clip.itemCount == 0) return null

            val description = clip.description
            val hasText = description?.hasMimeType(ClipDescription.MIMETYPE_TEXT_PLAIN) == true ||
                description?.hasMimeType(ClipDescription.MIMETYPE_TEXT_HTML) == true
            if (!hasText) return null

            val item = clip.getItemAt(0)
            (item.text ?: item.htmlText)?.toString()?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }
}
