package com.longestpipe.tlp.inbox

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle

/**
 * "Send to inbox" in other apps' share menus (Gallery, Files, a browser…). Accepts only content://
 * URIs the sharing app granted, and plain text; never file paths. Hands them to InboxActivity
 * (not exported) for preview and confirmation, then closes.
 */
class ShareReceiverActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = ArrayList<Uri>()
        @Suppress("DEPRECATION")
        when (intent?.action) {
            Intent.ACTION_SEND -> (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let(uris::add)
            Intent.ACTION_SEND_MULTIPLE -> intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let(uris::addAll)
        }
        val ok = uris.filter { it.scheme == "content" && it.authority != "$packageName.files" }.take(50)
        val text = intent?.getStringExtra(Intent.EXTRA_TEXT)?.takeIf { ok.isEmpty() && it.isNotBlank() }?.take(200_000)
        if (ok.isNotEmpty() || text != null) {
            val fwd = Intent(this, InboxActivity::class.java)
                .putParcelableArrayListExtra(InboxActivity.EXTRA_URIS, ArrayList(ok))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (text != null) fwd.putExtra(InboxActivity.EXTRA_SHARED_TEXT, text)
            if (ok.isNotEmpty()) fwd.clipData = android.content.ClipData.newRawUri("", ok[0]).apply { ok.drop(1).forEach { addItem(android.content.ClipData.Item(it)) } }
            startActivity(fwd)
        }
        finish()
    }
}
