package com.file.manager.v2

import android.Manifest
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.file.manager.v2.data.Access
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.Cleaner
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.JunkType
import com.file.manager.v2.data.SortMode
import com.file.manager.v2.data.StorageIndex
import com.file.manager.v2.data.Trash
import com.file.manager.v2.data.TrashEntry
import com.file.manager.v2.data.Volume
import com.file.manager.v2.data.VolumeKind
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import rikka.shizuku.Shizuku

class OpenRequest(val file: File, val choose: Boolean)

class ArchiveRequest(val file: File, val extract: Boolean)

data class Clipboard(val files: List<File>, val move: Boolean)

data class Preferences(
    val theme: Int = 0,
    val monet: Boolean = false,
    val accent: Int = 0,
    val liquidGlass: Boolean = true,
    val icons3d: Boolean = true,
    val startPage: Int = 0,
    val grid: Boolean = false,
    val thumbnails: Boolean = true,
    val hidden: Boolean = false,
    val foldersFirst: Boolean = true,
    val sort: SortMode = SortMode.Name,
    val descending: Boolean = false,
    val recycle: Boolean = true,
    val confirmDelete: Boolean = true,
    val rootFolder: Boolean = false
)

data class AccessState(
    val shizukuRunning: Boolean = false,
    val shizukuGranted: Boolean = false,
    val rootChecking: Boolean = false,
    val rootGranted: Boolean = false
)

class FileViewModel(application: Application) : AndroidViewModel(application) {
    private val store = application.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private var loadJob: Job? = null
    private var searchJob: Job? = null
    private var indexJob: Job? = null
    private var junkJob: Job? = null
    private var indexedAt = 0L

    var volumes by mutableStateOf(Files.volumes(application))
        private set

    /** Volumes without the root file system; the recycle bin and junk cleaner only touch these. */
    val storages: List<Volume>
        get() = volumes.filter { it.kind != VolumeKind.Root }

    var access by mutableStateOf(AccessState())
        private set

    var preferences by mutableStateOf(load())
        private set
    var favorites by mutableStateOf(store.getStringSet("favorites", emptySet()).orEmpty().toSet())
        private set
    var hasAccess by mutableStateOf(false)
        private set
    var root by mutableStateOf(volumes.first().root)
        private set
    var directory by mutableStateOf(volumes.first().root)
        private set
    private var entries by mutableStateOf(emptyList<FileItem>())
    val items: List<FileItem>
        get() = sorted(entries)
    var selection by mutableStateOf(emptySet<File>())
        private set
    var clipboard by mutableStateOf<Clipboard?>(null)
        private set
    var index by mutableStateOf<StorageIndex?>(null)
        private set
    var trash by mutableStateOf(emptyList<TrashEntry>())
        private set
    var searching by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var deepSearch by mutableStateOf(false)
        private set
    var results by mutableStateOf(emptyList<FileItem>())
        private set
    private var listing by mutableStateOf(false)
    private var finding by mutableStateOf(false)
    val loading: Boolean
        get() = listing || finding
    var draftFile by mutableStateOf<File?>(null)
    var draft by mutableStateOf<String?>(null)
    var draftChanged by mutableStateOf(false)
    var indexing by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var junk by mutableStateOf<Map<JunkType, List<FileItem>>?>(null)
        private set
    var scanning by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var requestedPage by mutableStateOf<Int?>(null)
    var pendingDelete by mutableStateOf<List<File>?>(null)

    fun sorted(list: List<FileItem>) =
        Files.sort(list, preferences.sort, preferences.descending, preferences.foldersFirst)

    fun refreshVolumes() {
        val found = Files.volumes(getApplication()).toMutableList()
        if (preferences.rootFolder && access.rootGranted) {
            found.add(Volume("Root file system", File("/"), VolumeKind.Root))
        }
        volumes = found
        if (volumes.none { it.root == root }) {
            root = volumes.first().root
            navigate(root)
        }
    }

    fun refreshAccess() {
        refreshVolumes()
        hasAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            getApplication<Application>()
                .checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        refresh()
        if (System.currentTimeMillis() - indexedAt > 60_000) refreshIndex()
    }

    fun refresh() {
        if (!hasAccess) return
        loadJob?.cancel()
        val target = directory
        val hidden = preferences.hidden
        loadJob = viewModelScope.launch {
            listing = true
            val result = withContext(Dispatchers.IO) { runCatching { Files.list(target, hidden) } }
            result.onFailure { message = it.message }
            entries = result.getOrDefault(emptyList())
            selection = selection.filter { it.exists() }.toSet()
            listing = false
        }
        runSearch()
    }

    fun refreshIndex() {
        if (!hasAccess) return
        indexJob?.cancel()
        indexJob = viewModelScope.launch {
            indexing = true
            val result = withContext(Dispatchers.IO) {
                runCatching { Files.scan(volumes.first().root) { ensureActive() } }
            }
            ensureActive()
            result.onSuccess {
                index = it
                indexedAt = System.currentTimeMillis()
            }
            indexing = false
        }
    }

    fun refreshTrash() {
        if (!hasAccess) return
        viewModelScope.launch {
            trash = withContext(Dispatchers.IO) { runCatching { Trash.list(storages) }.getOrDefault(emptyList()) }
        }
    }

    fun scanJunk() {
        if (!hasAccess) return
        junkJob?.cancel()
        junkJob = viewModelScope.launch {
            scanning = true
            val result = withContext(Dispatchers.IO) {
                runCatching { Cleaner.scan(storages) { ensureActive() } }
            }
            ensureActive()
            result.onFailure { message = it.message }
            junk = result.getOrDefault(emptyMap())
            scanning = false
        }
    }

    fun clean(types: Set<JunkType>) {
        val found = junk ?: return
        val recycle = preferences.recycle
        execute(if (recycle) "Moved to recycle bin" else "Cleaned") {
            val files = types.flatMap { type ->
                found[type].orEmpty().map { it.file }.filter { Cleaner.matches(type, it, storages) }
            }
            if (recycle) Trash.move(files, storages) else Files.delete(files)
        }
    }

    fun openFolder(target: File) {
        if (hasAccess && !target.isDirectory && !Access.supports(target)) {
            message = "Folder was not found"
            return
        }
        root = volumes.firstOrNull { target.absolutePath.startsWith(it.root.absolutePath) }?.root
            ?: volumes.first().root
        navigate(target)
        requestedPage = 1
    }

    fun openSearch() {
        openFolder(volumes.first().root)
        searching = true
        deepSearch = true
    }

    fun navigate(target: File) {
        closeSearch()
        directory = target
        entries = emptyList()
        selection = emptySet()
        refresh()
    }

    fun navigateUp() {
        if (directory != root) navigate(directory.parentFile ?: root)
    }

    fun toggleSearch() {
        if (searching) closeSearch() else searching = true
    }

    fun closeSearch() {
        searching = false
        query = ""
        deepSearch = false
        results = emptyList()
        searchJob?.cancel()
        finding = false
    }

    fun search(text: String, deep: Boolean) {
        query = text
        deepSearch = deep
        results = emptyList()
        runSearch()
    }

    fun toggle(file: File) {
        selection = if (file in selection) selection - file else selection + file
    }

    fun select(files: Collection<File>) {
        selection = files.toSet()
    }

    fun toggleFavorite(folder: File) {
        val path = folder.absolutePath
        favorites = if (path in favorites) favorites - path else favorites + path
        store.edit().putStringSet("favorites", favorites).apply()
    }

    var openRequest by mutableStateOf<OpenRequest?>(null)

    var archiveRequest by mutableStateOf<ArchiveRequest?>(null)

    val archive = ArchiveSession(viewModelScope) { text, remove ->
        message = text
        refresh()
        refreshIndex()
        if (remove.isNotEmpty()) delete(remove)
    }

    fun openArchive(file: File, extract: Boolean = false) {
        archiveRequest = ArchiveRequest(file, extract)
    }

    fun openFile(file: File, choose: Boolean = false) {
        // Arsip selalu dibuka isinya langsung; "Open with" tetap tersedia
        // lewat sheet aksi (choose = true).
        if (!choose && Archives.supports(file)) {
            openArchive(file)
        } else {
            openRequest = OpenRequest(file, choose)
        }
    }

    fun defaultApp(extension: String): String? = store.getString("open_${extension.lowercase()}", null)

    fun setDefaultApp(extension: String, value: String?) {
        if (extension.isEmpty()) return
        store.edit().putString("open_${extension.lowercase()}", value).apply()
    }

    fun clearDefaultApps() {
        val editor = store.edit()
        store.all.keys.filter { it.startsWith("open_") }.forEach { editor.remove(it) }
        editor.apply()
        message = "Default apps cleared"
    }

    fun clearFavorites() {
        favorites = emptySet()
        store.edit().remove("favorites").apply()
        message = "Favorites cleared"
    }

    fun copy(files: List<File>, move: Boolean) {
        clipboard = Clipboard(files, move)
        selection = emptySet()
    }

    fun clearClipboard() {
        clipboard = null
    }

    fun paste() {
        val pending = clipboard ?: return
        val target = directory
        execute("Paste completed") {
            Files.transfer(pending.files, target, pending.move)
            if (pending.move) withContext(Dispatchers.Main) { clipboard = null }
        }
    }

    fun create(name: String, folder: Boolean) {
        val target = directory
        execute("Created $name") { Files.create(target, name, folder) }
    }

    fun rename(file: File, name: String) = execute("Renamed") { Files.rename(file, name) }

    fun requestDelete(files: List<File>) {
        if (preferences.confirmDelete) pendingDelete = files else delete(files)
    }

    fun delete(files: List<File>) {
        // Restricted files cannot be moved to the recycle bin, so they are always deleted directly.
        val recycle = preferences.recycle && files.none { !it.canWrite() && Access.supports(it) }
        execute(if (recycle) "Moved to recycle bin" else "Deleted") {
            if (recycle) Trash.move(files, storages) else Files.delete(files)
        }
    }

    fun duplicate(files: List<File>) = execute("Duplicated") { Files.duplicate(files) }

    fun zip(files: List<File>) {
        val target = files.firstOrNull()?.parentFile ?: return
        execute("Archive created") { Files.zip(files, target) }
    }

    fun restore(entry: TrashEntry) = execute("Restored") { Trash.restore(entry) }

    fun purge(list: List<TrashEntry>) = execute("Permanently deleted") { Trash.remove(list) }

    fun closeDraft() {
        draftFile = null
        draft = null
        draftChanged = false
    }

    fun update(change: Preferences.() -> Preferences) {
        val previous = preferences
        preferences = previous.change()
        save(preferences)
        if (previous.hidden != preferences.hidden) refresh()
        if (previous.rootFolder != preferences.rootFolder) refreshVolumes()
    }

    fun resetPreferences() {
        update { Preferences() }
        message = "Settings restored"
    }

    private fun runSearch() {
        searchJob?.cancel()
        finding = false
        val text = query
        if (!deepSearch || text.isBlank()) return
        val target = directory
        val hidden = preferences.hidden
        searchJob = viewModelScope.launch {
            delay(300)
            finding = true
            val found = withContext(Dispatchers.IO) {
                runCatching { Files.search(target, text, hidden) { ensureActive() } }
            }
            ensureActive()
            results = found.getOrDefault(emptyList())
            finding = false
        }
    }

    private fun execute(success: String, block: suspend () -> Unit) {
        if (busy) return
        busy = true
        selection = emptySet()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { block() } }
            message = result.exceptionOrNull()?.let { it.message ?: "Operation failed" } ?: success
            busy = false
            refresh()
            refreshIndex()
            refreshTrash()
        }
    }

    private fun load(): Preferences {
        val base = Preferences()
        return Preferences(
            theme = store.getInt("theme", base.theme),
            monet = store.getBoolean("monet", base.monet),
            accent = store.getInt("accent", base.accent),
            liquidGlass = store.getBoolean("liquidGlass", base.liquidGlass),
            icons3d = store.getBoolean("icons3d", base.icons3d),
            startPage = store.getInt("startPage", base.startPage),
            grid = store.getBoolean("grid", base.grid),
            thumbnails = store.getBoolean("thumbnails", base.thumbnails),
            hidden = store.getBoolean("hidden", base.hidden),
            foldersFirst = store.getBoolean("foldersFirst", base.foldersFirst),
            sort = SortMode.entries.getOrElse(store.getInt("sort", 0)) { base.sort },
            descending = store.getBoolean("descending", base.descending),
            recycle = store.getBoolean("recycle", base.recycle),
            confirmDelete = store.getBoolean("confirmDelete", base.confirmDelete),
            rootFolder = store.getBoolean("rootFolder", base.rootFolder)
        )
    }

    private fun save(value: Preferences) {
        store.edit()
            .putInt("theme", value.theme)
            .putBoolean("monet", value.monet)
            .putInt("accent", value.accent)
            .putBoolean("liquidGlass", value.liquidGlass)
            .putBoolean("icons3d", value.icons3d)
            .putInt("startPage", value.startPage)
            .putBoolean("grid", value.grid)
            .putBoolean("thumbnails", value.thumbnails)
            .putBoolean("hidden", value.hidden)
            .putBoolean("foldersFirst", value.foldersFirst)
            .putInt("sort", value.sort.ordinal)
            .putBoolean("descending", value.descending)
            .putBoolean("recycle", value.recycle)
            .putBoolean("confirmDelete", value.confirmDelete)
            .putBoolean("rootFolder", value.rootFolder)
            .apply()
    }

    fun requestShizukuPermission() {
        if (!Access.shizukuRunning() || Access.shizukuGranted()) return
        Access.requestShizuku()
    }

    fun checkRoot() {
        if (access.rootChecking) return
        access = access.copy(rootChecking = true)
        viewModelScope.launch {
            val granted = withContext(Dispatchers.IO) { Access.probeRoot() }
            access = access.copy(rootChecking = false, rootGranted = granted)
            Access.rootAvailable = granted
            refreshVolumes()
        }
    }

    private fun syncAccess() {
        val granted = Access.shizukuGranted()
        access = access.copy(shizukuRunning = Access.shizukuRunning(), shizukuGranted = granted)
        Access.shizukuAvailable = granted
        refresh()
    }

    private val binderListener = Shizuku.OnBinderReceivedListener { syncAccess() }
    private val binderDeadListener = Shizuku.OnBinderDeadListener { syncAccess() }
    private val permissionListener = Shizuku.OnRequestPermissionResultListener { _, _ -> syncAccess() }

    private val storageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = refreshVolumes()
    }

    init {
        val filter = IntentFilter()
        filter.addAction(Intent.ACTION_MEDIA_MOUNTED)
        filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED)
        filter.addAction(Intent.ACTION_MEDIA_REMOVED)
        filter.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL)
        filter.addDataScheme("file")
        ContextCompat.registerReceiver(application, storageReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderListener)
            Shizuku.addBinderDeadListener(binderDeadListener)
            Shizuku.addRequestPermissionResultListener(permissionListener)
        }
        if (preferences.rootFolder) checkRoot()
    }

    override fun onCleared() {
        getApplication<Application>().unregisterReceiver(storageReceiver)
        runCatching { Shizuku.removeBinderReceivedListener(binderListener) }
        runCatching { Shizuku.removeBinderDeadListener(binderDeadListener) }
        runCatching { Shizuku.removeRequestPermissionResultListener(permissionListener) }
    }
}
