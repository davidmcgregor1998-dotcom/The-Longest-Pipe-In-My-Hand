package com.longestpipe.tlp.bridge

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Bridge contract v0 (README "Proposed bridge contract").
 *
 * Envelope: {"version":1,"type":"openApp|capture|openArchive|assistant|broadcast","payload":{}}
 *
 * Every payload is untrusted. Parsing only ever yields one of the closed set of
 * actions below; nothing here can name a URL, intent, shell command or file path.
 */
sealed interface BridgeAction {
    /** openApp with no package: show the native app list. */
    data object OpenAppList : BridgeAction

    /** openApp with a package: launch it only if LauncherApps resolves it. */
    data class OpenApp(val packageName: String) : BridgeAction

    data object Capture : BridgeAction
    data object OpenArchive : BridgeAction
    data object Assistant : BridgeAction

    /** A deliberate, finite session. Nothing is enforced yet. */
    data class Broadcast(val minutes: Int) : BridgeAction
}

sealed interface ParseResult {
    data class Accepted(val action: BridgeAction) : ParseResult
    data class Rejected(val reason: String) : ParseResult
}

object BridgeProtocol {
    const val VERSION = 1
    const val MAX_MESSAGE_CHARS = 4096
    const val MIN_BROADCAST_MINUTES = 1
    const val MAX_BROADCAST_MINUTES = 180

    // Android package names: two or more dot-separated Java identifiers.
    private val PACKAGE_NAME = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")
    private const val MAX_PACKAGE_CHARS = 255

    fun parse(raw: String?): ParseResult {
        if (raw == null) return reject("empty message")
        if (raw.length > MAX_MESSAGE_CHARS) return reject("message too long")

        val root = try {
            JSONTokener(raw).nextValue() as? JSONObject ?: return reject("not a JSON object")
        } catch (e: JSONException) {
            return reject("invalid JSON")
        }

        val version = root.opt("version")
        if (version !is Int || version != VERSION) return reject("unsupported version")

        val type = root.opt("type") as? String ?: return reject("missing type")

        val payload: JSONObject = when (val p = root.opt("payload")) {
            null, JSONObject.NULL -> JSONObject()
            is JSONObject -> p
            else -> return reject("payload must be an object")
        }

        return when (type) {
            "openApp" -> parseOpenApp(payload)
            "capture" -> ParseResult.Accepted(BridgeAction.Capture)
            "openArchive" -> ParseResult.Accepted(BridgeAction.OpenArchive)
            "assistant" -> ParseResult.Accepted(BridgeAction.Assistant)
            "broadcast" -> parseBroadcast(payload)
            else -> reject("unknown type")
        }
    }

    private fun parseOpenApp(payload: JSONObject): ParseResult {
        if (!payload.has("package")) return ParseResult.Accepted(BridgeAction.OpenAppList)
        val pkg = payload.opt("package") as? String ?: return reject("package must be a string")
        if (pkg.length > MAX_PACKAGE_CHARS || !PACKAGE_NAME.matches(pkg)) {
            return reject("invalid package name")
        }
        return ParseResult.Accepted(BridgeAction.OpenApp(pkg))
    }

    private fun parseBroadcast(payload: JSONObject): ParseResult {
        val minutes = payload.opt("minutes")
        if (minutes !is Int) return reject("minutes must be an integer")
        if (minutes !in MIN_BROADCAST_MINUTES..MAX_BROADCAST_MINUTES) {
            return reject("minutes out of range")
        }
        return ParseResult.Accepted(BridgeAction.Broadcast(minutes))
    }

    private fun reject(reason: String) = ParseResult.Rejected(reason)
}
