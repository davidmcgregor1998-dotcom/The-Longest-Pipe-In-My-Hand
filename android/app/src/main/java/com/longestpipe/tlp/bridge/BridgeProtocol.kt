package com.longestpipe.tlp.bridge

import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * Bridge contract v0 (README "Proposed bridge contract").
 *
 * Envelope: {"version":1,"type":"openApp|openEssential|openMusic|openMusicService|openLove|openNotices|inspiration|capture|openArchive|assistant|broadcast","payload":{}}
 *
 * Every payload is untrusted. Parsing only ever yields one of the closed set of
 * actions below; nothing here can name a URL, intent, shell command or file path.
 */
sealed interface BridgeAction {
    /** openApp with no package: show the native app list. */
    data object OpenAppList : BridgeAction
    data object ImportAirs : BridgeAction
    data class ExportAirMidi(val file: String, val title: String) : BridgeAction

    /** openApp with a package: launch it only if LauncherApps resolves it. */
    data class OpenApp(val packageName: String) : BridgeAction

    /** mode is null (treated as a note), "note" or "voice". */
    data class Capture(val mode: String?) : BridgeAction

    /** Open today's inspiration item from the private archive (payload must be empty). */
    data object OpenInspiration : BridgeAction

    /** One of the closed set of system essentials the home may open directly. */
    data class OpenEssential(val target: String) : BridgeAction
    /** Music chamber: the chosen player app, or the saved TLP recordings (never starts recording). */
    data class OpenMusic(val target: String) : BridgeAction
    /** Listening chamber: one of the allowlisted services; native resolves package and fallback. */
    data class OpenMusicService(val service: String) : BridgeAction
    /** The L room: breathe, move, glow (crown-light meditation) or prayers. */
    data class OpenLove(val target: String) : BridgeAction
    /** The notifications reader (explains notification access if it is off). Payload must be empty. */
    data object OpenNotices : BridgeAction

    data object OpenArchive : BridgeAction
    data object Assistant : BridgeAction

    /** A deliberate, finite session. Nothing is enforced yet. */
    data class Broadcast(val minutes: Int) : BridgeAction

    /** The morning: David says this step is done (native checks it's the current step and its time is up). */
    data class MorningStep(val stage: String) : BridgeAction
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
            "capture" -> parseCapture(payload)
            "openEssential" -> parseEssential(payload)
            "importAirs" -> if (payload.length() == 0) ParseResult.Accepted(BridgeAction.ImportAirs) else reject("no payload")
            "exportAirMidi" -> {
                val file = payload.opt("file") as? String ?: return reject("missing MIDI")
                val title = payload.opt("title") as? String ?: return reject("missing title")
                if (payload.length() != 2 || title.length > 180 ||
                    !com.longestpipe.tlp.airs.AirPacks.MIDI.matches(file)) return reject("invalid MIDI")
                ParseResult.Accepted(BridgeAction.ExportAirMidi(file, title))
            }
            "openMusic" -> {
                val target = payload.opt("target") as? String
                if (target in MUSIC_TARGETS) ParseResult.Accepted(BridgeAction.OpenMusic(target!!)) else reject("unsupported music target")
            }
            "openMusicService" -> {
                val service = payload.opt("service") as? String
                if (service in MUSIC_SERVICES && payload.length() == 1) ParseResult.Accepted(BridgeAction.OpenMusicService(service!!))
                else reject("unsupported music service")
            }
            "openNotices" -> if (payload.length() == 0) ParseResult.Accepted(BridgeAction.OpenNotices) else reject("openNotices takes no payload")
            "openLove" -> {
                val target = payload.opt("target") as? String
                if (target in LOVE_TARGETS && payload.length() == 1) ParseResult.Accepted(BridgeAction.OpenLove(target!!))
                else reject("unsupported love target")
            }
            "inspiration" -> if (payload.length() == 0) ParseResult.Accepted(BridgeAction.OpenInspiration) else reject("inspiration takes no payload")
            "openArchive" -> ParseResult.Accepted(BridgeAction.OpenArchive)
            "assistant" -> ParseResult.Accepted(BridgeAction.Assistant)
            "broadcast" -> parseBroadcast(payload)
            "morningStep" -> {
                val stage = payload.opt("stage") as? String
                if (stage in com.longestpipe.tlp.morning.MorningRules.STAGES && payload.length() == 1) ParseResult.Accepted(BridgeAction.MorningStep(stage!!))
                else reject("unsupported morning step")
            }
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

    /** Supported capture modes. Extend deliberately; anything else is rejected. */
    val CAPTURE_MODES = setOf("note", "voice")

    /** Music chamber targets. */
    val MUSIC_TARGETS = setOf("player", "recordings")

    /** Listening services (ids only; packages live in MusicService). */
    val MUSIC_SERVICES = com.longestpipe.tlp.apps.MusicService.IDS

    /** The L room's practices. */
    val LOVE_TARGETS = setOf("breathe", "move", "glow", "prayers", "prayer")

    /** The only targets openEssential accepts. Resolved by native code, never by package name. */
    val ESSENTIAL_TARGETS = setOf("camera", "messages", "calls")

    private fun parseEssential(payload: JSONObject): ParseResult {
        val target = payload.opt("target") as? String ?: return reject("target must be a string")
        if (target !in ESSENTIAL_TARGETS) return reject("unsupported essential")
        return ParseResult.Accepted(BridgeAction.OpenEssential(target))
    }

    private fun parseCapture(payload: JSONObject): ParseResult {
        if (!payload.has("mode")) return ParseResult.Accepted(BridgeAction.Capture(null))
        val mode = payload.opt("mode") as? String ?: return reject("mode must be a string")
        if (mode !in CAPTURE_MODES) return reject("unsupported capture mode")
        return ParseResult.Accepted(BridgeAction.Capture(mode))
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
