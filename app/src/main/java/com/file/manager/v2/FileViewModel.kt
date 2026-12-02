package com.file.manager.v2

import android.Manifest
import android.app.Application
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.file.manager.v2.data.FileItem
import com.file.manager.v2.data.Files
import com.file.manager.v2.data.SortMode
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class Clipboard(val files: List<File>, val move: Boolean)

class FileViewModel(application: Application) : AndroidViewModel(application) {
    private val preferences = application.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private var loadJob: Job? = null

    val volumes = Files.volumes(application)

    var hasAccess by mutableStateOf(false)
        private set
    var root by mutableStateOf(volumes.first().root)
        private set
    var directory by mutableStateOf(volumes.first().root)
        private set
    var items by mutableStateOf(emptyList<FileItem>())
        private set
    var selection by mutableStateOf(emptySet<File>())
        private set
    var clipboard by mutableStateOf<Clipboard?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    var themeMode by mutableStateOf(preferences.getInt("theme", 0))
        private set
    var monet by mutableStateOf(preferences.getBoolean("monet", false))
        private set
    var showHidden by mutableStateOf(preferences.getBoolean("hidden", false))
        private set
    var sort by mutableStateOf(SortMode.entries[preferences.getInt("sort", 0)])
        private set

    fun refreshAccess() {
        hasAccess = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Environment.isExternalStorageManager()
        } else {
            getApplication<Application>()
                .checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        }
        if (hasAccess) refresh()
    }

    fun refresh() {
        if (!hasAccess) return
        loadJob?.cancel()
        val target = directory
        val hidden = showHidden
        val mode = sort
        loadJob = viewModelScope.launch {
            loading = true
            val result = withContext(Dispatchers.IO) { runCatching { Files.list(target, hidden, mode) } }
            result.onFailure { message = it.message }
            items = result.getOrDefault(emptyList())
            selection = selection.filter { it.exists() }.toSet()
            loading = false
        }
    }

    fun openVolume(volume: File, target: File = volume) {
        root = volume
        navigate(target)
    }

    fun navigate(target: File) {
        directory = target
        items = emptyList()
        selection = emptySet()
        refresh()
    }

    fun navigateUp(): Boolean {
        if (directory == root) return false
        navigate(directory.parentFile ?: root)
        return true
    }

    fun toggle(file: File) {
        selection = if (file in selection) selection - file else selection + file
    }

    fun select(files: Collection<File>) {
        selection = files.toSet()
    }

    fun copy(move: Boolean) {
        clipboard = Clipboard(selection.toList(), move)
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

    fun delete(files: List<File>) = execute("Deleted") { Files.delete(files) }

    fun zip(files: List<File>) {
        val target = directory
        execute("Archive created") { Files.zip(files, target) }
    }

    fun unzip(file: File) {
        val target = directory
        execute("Extracted") { Files.unzip(file, target) }
    }

    fun updateTheme(value: Int) {
        themeMode = value
        preferences.edit().putInt("theme", value).apply()
    }

    fun updateMonet(value: Boolean) {
        monet = value
        preferences.edit().putBoolean("monet", value).apply()
    }

    fun updateHidden(value: Boolean) {
        showHidden = value
        preferences.edit().putBoolean("hidden", value).apply()
        refresh()
    }

    fun updateSort(value: SortMode) {
        sort = value
        preferences.edit().putInt("sort", value.ordinal).apply()
        refresh()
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
        }
    }
}
