package com.longestpipe.tlp.bridge

import android.webkit.JavascriptInterface

/**
 * Exposed to the page as window.TLPNative. One method, one string argument.
 * Validation happens in BridgeProtocol; this class only forwards.
 */
class NativeBridge(private val onMessage: (String) -> Unit) {
    @JavascriptInterface
    fun dispatch(json: String?) {
        if (json != null) onMessage(json)
    }
}
