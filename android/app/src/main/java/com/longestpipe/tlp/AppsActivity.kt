package com.longestpipe.tlp

import android.app.AlertDialog
import android.content.Intent
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.LruCache
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.longestpipe.tlp.apps.AppCatalog
import com.longestpipe.tlp.apps.AppEntry
import com.longestpipe.tlp.apps.Essential
import com.longestpipe.tlp.apps.FolderRules
import com.longestpipe.tlp.apps.FolderStore
import java.util.concurrent.Executors

/**
 * Apps, in folders (15 Dec redesign). Favourites first, then folders sorted from Android's app
 * category or the package name; David's own moves override and persist. Folders open and close
 * and remember it. Typing in the search box shows matching apps from every folder. Long-press an
 * app: favourite, move to a folder (or a new one), put back, or App info. Settings live behind ⚙.
 */
class AppsActivity : ComponentActivity() {

    private sealed interface Row {
        data class Folder(val name: String, val count: Int, val open: Boolean) : Row
        data class App(val entry: AppEntry) : Row
        data class Ess(val essential: Essential) : Row
        data class Note(val text: String) : Row
    }

    private val store by lazy { FolderStore(this) }
    private var all: List<AppEntry> = emptyList()
    private val icons = LruCache<String, Drawable>(300)
    private val iconLoader = Executors.newSingleThreadExecutor()
    private var filter = ""
    private val adapter = RowAdapter()
    private val ESSENTIALS = "Essentials"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = Ui.dp(this, 9f)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Ui.BLACK); setPadding(pad, pad / 2, pad, 0) }

        // slim top bar: ← · Apps · ⚙
        val bar = FrameLayout(this)
        bar.addView(Ui.button(this, "←") { finish() }.apply { textSize = 20f; minWidth = Ui.dp(context, 44f); gravity = Gravity.CENTER },
            FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
        bar.addView(Ui.text(this, "Apps", 17f).apply { gravity = Gravity.CENTER }, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        bar.addView(Ui.button(this, "⚙") { startActivity(Intent(this, SettingsActivity::class.java)) }.apply {
            textSize = 20f; minWidth = Ui.dp(context, 44f); gravity = Gravity.CENTER; contentDescription = "Settings"
        }, FrameLayout.LayoutParams(-2, -2, Gravity.END or Gravity.CENTER_VERTICAL))
        root.addView(bar, LinearLayout.LayoutParams(-1, Ui.dp(this, 48f)))

        root.addView(EditText(this).apply {
            hint = "search"; setHintTextColor(Ui.DIM); setTextColor(Ui.TEXT); highlightColor = Ui.HIGHLIGHT
            typeface = Ui.FACE; textSize = 15f; isSingleLine = true
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            imeOptions = EditorInfo.IME_ACTION_GO
            background = Ui.outline(); setPadding(pad, 0, pad, 0); minHeight = Ui.dp(this@AppsActivity, 40f)
            setOnEditorActionListener { _, _, _ -> // Enter opens the first match
                (adapter.rows.firstOrNull { it is Row.App } as? Row.App)?.let { open(it.entry) }; true
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
                override fun afterTextChanged(s: Editable?) { filter = s?.toString().orEmpty().trim(); refresh() }
            })
        }, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = pad / 2 })

        root.addView(ListView(this).apply {
            adapter = this@AppsActivity.adapter; divider = null; setBackgroundColor(Ui.BLACK)
            setOnItemClickListener { _, _, pos, _ -> onRow(this@AppsActivity.adapter.rows[pos]) }
            setOnItemLongClickListener { _, _, pos, _ ->
                when (val r = this@AppsActivity.adapter.rows[pos]) {
                    is Row.App -> { appMenu(r.entry); true }
                    is Row.Folder -> { folderMenu(r.name); true }
                    else -> false
                }
            }
        }, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
    }

    override fun onResume() {
        super.onResume()
        if (com.longestpipe.tlp.morning.Morning.guard(this)) return
        // reload each visit so installs/uninstalls appear; scrolling apps are hidden (the way in is Broadcast)
        all = AppCatalog.load(this).filterNot { com.longestpipe.tlp.broadcast.Scrolling.isScrolling(this, it.component.packageName) }
        refresh()
        val snapshot = all
        iconLoader.execute {
            var loaded = 0
            for (e in snapshot) { val k = FolderStore.key(e); if (icons.get(k) == null) e.icon()?.let { icons.put(k, it); loaded++ } }
            if (loaded > 0) runOnUiThread { if (!isDestroyed) adapter.notifyDataSetChanged() }
        }
    }

    override fun onDestroy() { iconLoader.shutdownNow(); super.onDestroy() }

    private fun autoFolder(e: AppEntry) = FolderRules.auto(e.component.packageName, FolderStore.category(e))

    private fun refresh() {
        val rows = ArrayList<Row>()
        if (filter.isNotEmpty()) {
            val hits = all.filter { it.label.contains(filter, ignoreCase = true) }
            if (hits.isEmpty()) rows += Row.Note("nothing called \"$filter\"")
            hits.forEach { rows += Row.App(it) }
        } else {
            val groups = FolderRules.group(all, { FolderStore.key(it) }, { autoFolder(it) }, store.manual())
            val names = FolderRules.order(groups.keys + store.made() + FolderRules.FAVOURITES)
            for (name in names) {
                if (name == FolderRules.FAVOURITES) {
                    // Favourites, then the essentials folder right under it
                    addFolder(rows, name, groups[name].orEmpty(), defaultOpen = true)
                    val open = store.isOpen(ESSENTIALS, false)
                    rows += Row.Folder(ESSENTIALS, Essential.entries.size, open)
                    if (open) Essential.entries.forEach { rows += Row.Ess(it) }
                } else addFolder(rows, name, groups[name].orEmpty(), defaultOpen = false)
            }
        }
        adapter.submit(rows)
    }

    private fun addFolder(rows: MutableList<Row>, name: String, apps: List<AppEntry>, defaultOpen: Boolean) {
        val open = store.isOpen(name, defaultOpen)
        rows += Row.Folder(name, apps.size, open)
        if (!open) return
        if (apps.isEmpty()) rows += Row.Note(if (name == FolderRules.FAVOURITES) "long-press any app to add it here" else "empty")
        apps.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }).forEach { rows += Row.App(it) }
    }

    private fun onRow(r: Row) {
        when (r) {
            is Row.Folder -> { store.setOpen(r.name, !r.open); refresh() }
            is Row.App -> open(r.entry)
            is Row.Ess -> if (!r.essential.open(this)) Toast.makeText(this, "UNAVAILABLE", Toast.LENGTH_SHORT).show()
            is Row.Note -> Unit
        }
    }

    private fun open(e: AppEntry) { if (!AppCatalog.launch(this, e)) Toast.makeText(this, "UNAVAILABLE", Toast.LENGTH_SHORT).show() }

    private fun dialog() = AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)

    private fun appMenu(e: AppEntry) {
        val key = FolderStore.key(e)
        val manual = store.manual()[key]
        val fav = manual == FolderRules.FAVOURITES
        val auto = autoFolder(e)
        val items = buildList {
            add((if (fav) "Remove from Favourites" else "Add to Favourites") to { store.move(key, if (fav) null else FolderRules.FAVOURITES); refresh() })
            add("Move to folder…" to { chooseFolder(e) })
            if (manual != null && !fav) add("Put back in $auto" to { store.move(key, null); refresh() })
            val making = com.longestpipe.tlp.apps.MakingApps.isMaking(this@AppsActivity, e)
            add((if (making) "Take out of Making" else "Add to Making (music room)") to {
                com.longestpipe.tlp.apps.MakingApps.set(this@AppsActivity, e.component.packageName, !making)
                Toast.makeText(this@AppsActivity, if (making) "Taken out of Making" else "In the Making room now", Toast.LENGTH_SHORT).show()
            })
            add("Hide as a scrolling app" to {
                com.longestpipe.tlp.broadcast.Scrolling.mark(this@AppsActivity, e.component.packageName, true)
                all = all.filterNot { it.component.packageName == e.component.packageName }; refresh()
                Toast.makeText(this@AppsActivity, "Hidden · open it through Broadcast", Toast.LENGTH_LONG).show()
            })
            add("App info" to { AppCatalog.openDetails(this@AppsActivity, e) })
        }
        dialog().setTitle(e.label).setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private fun chooseFolder(e: AppEntry) {
        val names = FolderRules.order(FolderRules.group(all, { FolderStore.key(it) }, { autoFolder(it) }, store.manual()).keys + store.made() + FolderRules.FAVOURITES)
        val labels = names + "New folder…"
        dialog().setTitle("Move ${e.label} to").setItems(labels.toTypedArray()) { _, i ->
            if (i < names.size) { store.move(FolderStore.key(e), names[i]); refresh() } else newFolder { name -> store.make(name); store.move(FolderStore.key(e), name); store.setOpen(name, true); refresh() }
        }.show()
    }

    private fun newFolder(then: (String) -> Unit) {
        val input = EditText(this).apply { hint = "folder name"; isSingleLine = true; setTextColor(Ui.TEXT); setHintTextColor(Ui.DIM) }
        dialog().setTitle("New folder").setView(FrameLayout(this).apply {
            val p = Ui.dp(context, 20f); setPadding(p, p / 2, p, 0); addView(input)
        }).setPositiveButton("Make") { _, _ -> FolderRules.clean(input.text.toString()).takeIf { it.isNotEmpty() }?.let(then) }
            .setNegativeButton("Cancel", null).show()
    }

    private fun folderMenu(name: String) {
        if (name == ESSENTIALS || name == FolderRules.FAVOURITES) return
        val mine = store.manual().filterValues { it == name }.keys
        val items = buildList {
            if (name in store.made() || mine.isNotEmpty()) add("Empty this folder (apps go back where they were)" to {
                mine.forEach { store.move(it, null) }; store.unmake(name); refresh()
            })
        }
        if (items.isEmpty()) { Toast.makeText(this, "Long-press an app to move it", Toast.LENGTH_SHORT).show(); return }
        dialog().setTitle(name).setItems(items.map { it.first }.toTypedArray()) { _, i -> items[i].second() }.show()
    }

    private inner class RowAdapter : BaseAdapter() {
        var rows: List<Row> = emptyList(); private set
        fun submit(next: List<Row>) { rows = next; notifyDataSetChanged() }
        override fun getCount() = rows.size
        override fun getItem(position: Int): Row = rows[position]
        override fun getItemId(position: Int) = position.toLong()
        override fun getViewTypeCount() = 3
        override fun getItemViewType(position: Int) = when (rows[position]) { is Row.Folder -> 0; is Row.Note -> 2; else -> 1 }
        override fun isEnabled(position: Int) = rows[position] !is Row.Note

        override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
            val ctx = this@AppsActivity
            val tv = (convertView as? TextView) ?: TextView(ctx).apply { typeface = Ui.FACE; gravity = Gravity.CENTER_VERTICAL }
            tv.layoutParams = AbsListView.LayoutParams(-1, -2)
            val size = Ui.dp(ctx, 26f); val gap = Ui.dp(ctx, 12f)
            when (val r = rows[position]) {
                is Row.Folder -> {
                    tv.text = "${if (r.open) "▾" else "▸"}  ${r.name}   ${r.count}"
                    tv.setTextColor(if (r.open) Ui.HIGHLIGHT else Ui.TEXT); tv.textSize = 15f
                    tv.typeface = Typeface.create(Ui.FACE, Typeface.BOLD)
                    tv.minHeight = Ui.dp(ctx, 46f); tv.setPaddingRelative(Ui.dp(ctx, 2f), Ui.dp(ctx, 4f), 0, 0)
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                }
                is Row.App, is Row.Ess -> {
                    val label = if (r is Row.App) r.entry.label else (r as Row.Ess).essential.label
                    tv.text = label; tv.setTextColor(Ui.TEXT); tv.textSize = 15f; tv.typeface = Ui.FACE
                    tv.minHeight = Ui.dp(ctx, 44f)
                    val icon = (r as? Row.App)?.let { icons.get(FolderStore.key(it.entry)) }?.mutate()?.apply { setBounds(0, 0, size, size) }
                    tv.setCompoundDrawablesRelative(icon, null, null, null); tv.compoundDrawablePadding = gap
                    val indent = Ui.dp(ctx, if (filter.isEmpty()) 18f else 2f)
                    tv.setPaddingRelative(if (icon != null) indent else indent + size + gap, 0, 0, 0)
                }
                is Row.Note -> {
                    tv.text = r.text; tv.setTextColor(Ui.DIM); tv.textSize = 12f; tv.typeface = Ui.FACE
                    tv.minHeight = Ui.dp(ctx, 32f); tv.setPaddingRelative(Ui.dp(ctx, 20f), 0, 0, 0)
                    tv.setCompoundDrawablesRelative(null, null, null, null)
                }
            }
            return tv
        }
    }
}
