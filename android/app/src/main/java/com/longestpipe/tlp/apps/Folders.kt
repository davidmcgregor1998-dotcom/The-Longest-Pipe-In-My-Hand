package com.longestpipe.tlp.apps

import android.content.Context
import android.content.pm.ApplicationInfo

/**
 * App folders for the Apps list. Pure rules (unit-tested) decide a default folder from Android's
 * app category or, failing that, the package name; David's own moves override them and persist.
 */
object FolderRules {
    const val FAVOURITES = "Favourites"
    const val OTHER = "Other"

    /** Android ApplicationInfo.CATEGORY_* values (stable constants, inlined so this stays pure). */
    private val BY_CATEGORY = mapOf(
        0 to "Games", 1 to "Music & audio", 2 to "Video", 3 to "Photos", 4 to "Social",
        5 to "News & reading", 6 to "Maps & travel", 7 to "Work & tools", 8 to "System & tools",
    )

    private val BY_NAME = listOf(
        "Messages" to listOf("whatsapp", "signal", "telegram", "messaging", ".mms", "sms", "messenger", "discord", "slack", "thoughtcrime"),
        "Music & audio" to listOf("spotify", "soundcloud", "bandcamp", "ntslive", "music", "radio", "podcast", "audio", "mobmuplat", "shazam", "tidal", "deezer"),
        "Photos" to listOf("camera", "gallery", "photos", "snapseed", "lightroom"),
        "Social" to listOf("instagram", "facebook", "twitter", "tiktok", "reddit", "bluesky", "mastodon", "threads", "snapchat", "linkedin", "zhiliaoapp"),
        "Web" to listOf("chrome", "firefox", "browser", "brave", "duckduckgo", "opera", "vivaldi"),
        "Money" to listOf("bank", "monzo", "revolut", "paypal", "starling", "barclays", "natwest", "halifax", "lloyds", "santander", "nationwide", "wallet"),
        "Maps & travel" to listOf("maps", "citymapper", "trainline", "uber", "bolt", "tfgm", "railcard", "booking", "airbnb"),
        "Video" to listOf("youtube", "netflix", "iplayer", "vlc", "mubi", "twitch", "primevideo"),
        "AI" to listOf("openai", "chatgpt", "anthropic", "claude", "gemini", "perplexity"),
        "System & tools" to listOf("settings", "clock", "deskclock", "calculator", "calendar", "contacts", "dialer", "files", "documentsui", "unihertz", "android.vending", "torch", "weather", "recorder", "notes"),
    )

    /** Default folder for an app: Android's own category if declared, else a name guess, else Other. */
    fun auto(packageName: String, category: Int): String {
        BY_CATEGORY[category]?.let { return it }
        val p = packageName.lowercase()
        for ((folder, keys) in BY_NAME) if (keys.any { p.contains(it) }) return folder
        return OTHER
    }

    /** Folder order: Favourites, then alphabetical, Other last. */
    fun order(names: Collection<String>): List<String> =
        names.distinct().sortedWith(compareBy<String>({ if (it == FAVOURITES) 0 else if (it == OTHER) 2 else 1 }, { it.lowercase() }))

    /** Groups keys into folders: a manual choice wins, otherwise the auto folder. */
    fun <T> group(items: List<T>, key: (T) -> String, auto: (T) -> String, manual: Map<String, String>): Map<String, List<T>> {
        val out = LinkedHashMap<String, MutableList<T>>()
        for (it in items) out.getOrPut(manual[key(it)] ?: auto(it)) { mutableListOf() }.add(it)
        return out
    }

    fun clean(name: String): String = name.trim().replace(Regex("\\s+"), " ").take(28)
}

/** Where David's choices live: app → folder, and which folders are open. */
class FolderStore(c: Context) {
    private val p = c.getSharedPreferences("tlp.folders", Context.MODE_PRIVATE)

    fun manual(): Map<String, String> = p.all.entries.filter { it.key.startsWith("app:") }
        .associate { it.key.removePrefix("app:") to (it.value as? String).orEmpty() }.filterValues { it.isNotBlank() }

    fun move(appKey: String, folder: String?) {
        if (folder == null) p.edit().remove("app:$appKey").apply() else p.edit().putString("app:$appKey", FolderRules.clean(folder)).apply()
    }

    fun isOpen(folder: String, default: Boolean): Boolean = p.getBoolean("open:$folder", default)
    fun setOpen(folder: String, open: Boolean) = p.edit().putBoolean("open:$folder", open).apply()

    /** Folders David made, kept even while empty. */
    fun made(): Set<String> = p.getStringSet("made", emptySet()) ?: emptySet()
    fun make(folder: String) = p.edit().putStringSet("made", made() + FolderRules.clean(folder)).apply()
    fun unmake(folder: String) = p.edit().putStringSet("made", made() - folder).apply()

    companion object {
        fun key(e: AppEntry) = e.component.flattenToShortString() + "@" + e.user.hashCode()
        fun category(e: AppEntry): Int = try { e.info?.applicationInfo?.category ?: ApplicationInfo.CATEGORY_UNDEFINED } catch (_: Exception) { -1 }
    }
}
