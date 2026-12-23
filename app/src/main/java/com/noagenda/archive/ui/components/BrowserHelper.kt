package com.noagenda.archive.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.browser.customtabs.CustomTabsIntent

object BrowserHelper {
    fun openUrl(context: Context, url: String) {
        val safeUrl = url.trim()
        if (safeUrl.isBlank()) return
        val uri = Uri.parse(safeUrl)
        runCatching {
            val customTabsIntent = CustomTabsIntent.Builder()
                .setShowTitle(true)
                .build()
            customTabsIntent.launchUrl(context, uri)
        }.onFailure {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                })
            }.onFailure {
                Toast.makeText(context, "Unable to open link", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun openLightningOrCopy(context: Context, label: String, address: String) {
        copyToClipboard(context, label, address)
        if (!address.contains("@")) {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse("lightning:$address")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            runCatching { context.startActivity(intent) }
        }
    }

    fun copyToClipboard(context: Context, label: String, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, text))
        Toast.makeText(context, "Copied $label", Toast.LENGTH_SHORT).show()
    }

    fun shareEpisode(context: Context, title: String, episodeUrl: String, shownotesUrl: String?) {
        val body = buildString {
            append(title)
            append("\nListen: ")
            append(episodeUrl)
            if (!shownotesUrl.isNullOrBlank()) {
                append("\nShownotes: ")
                append(shownotesUrl)
            }
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TEXT, body)
        }
        context.startActivity(Intent.createChooser(intent, "Propagate the Formula"))
    }
}
