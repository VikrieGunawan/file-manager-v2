package com.file.manager.v2

import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.file.manager.v2.data.ArchiveInfo
import com.file.manager.v2.data.Archives
import com.file.manager.v2.data.Conflict
import com.file.manager.v2.data.Files
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class ExtractProgress(val testing: Boolean, val name: String, val done: Long, val total: Long)

data class ExtractOutcome(val success: Boolean, val message: String, val folder: File? = null)

class ArchiveSession(
    private val scope: CoroutineScope,
    private val finished: (String, List<File>) -> Unit
) {
    private var loadJob: Job? = null
    private var workJob: Job? = null

    var file by mutableStateOf<File?>(null)
        private set
    var info by mutableStateOf<ArchiveInfo?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var loading by mutableStateOf(false)
        private set
    var progress by mutableStateOf<ExtractProgress?>(null)
        private set
    var outcome by mutableStateOf<ExtractOutcome?>(null)
        private set
    var password by mutableStateOf("")

    fun open(target: File) {
        if (progress != null) return
        if (file != target) password = ""
        file = target
        outcome = null
        load()
    }

    fun load() {
        val target = file ?: return
        val secret = password
        loadJob?.cancel()
        loadJob = scope.launch {
            loading = true
            info = null
            error = null
            val result = withContext(Dispatchers.IO) {
                runCatching { Archives.read(target, secret) { ensureActive() } }
            }
            ensureActive()
            info = result.getOrNull()
            error = result.exceptionOrNull()?.let { it.message ?: "Cannot read this archive" }
            loading = false
        }
    }

    fun start(
        destination: File?,
        createFolder: Boolean,
        selected: Set<String>,
        conflict: Conflict,
        removeArchive: Boolean
    ) {
        val source = file ?: return
        val current = info ?: return
        if (progress != null) return
        val secret = password
        val testing = destination == null
        val total = current.items
            .filter { !it.directory && Archives.included(it.path, selected) }
            .sumOf { it.size }
        outcome = null
        progress = ExtractProgress(testing, "", 0L, total)
        workJob = scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    var created: File? = null
                    runCatching {
                        val target = destination?.let {
                            if (createFolder) Files.unique(it, Archives.baseName(source)) else it
                        }
                        if (target != null) {
                            val space = generateSequence(target) { it.parentFile }.first { it.exists() }.usableSpace
                            if (total > space) throw IOException("Not enough free space")
                            if (createFolder) created = target
                        }
                        var updated = 0L
                        val count = Archives.extract(source, target, secret, selected, conflict, { ensureActive() }) { name, done ->
                            val now = SystemClock.elapsedRealtime()
                            if (now - updated > 100) {
                                updated = now
                                progress = ExtractProgress(testing, name, done, total)
                            }
                        }
                        target to count
                    }.onFailure { created?.deleteRecursively() }
                }
                result.onSuccess { (target, count) ->
                    val skipped = if (count.skipped > 0) ", ${count.skipped} skipped" else ""
                    val text = if (testing) {
                        "Test passed: ${count.files} file(s) are readable$skipped"
                    } else {
                        "Extracted ${count.files} file(s)$skipped"
                    }
                    outcome = ExtractOutcome(true, text, target)
                    if (!testing) {
                        val remove = removeArchive && selected.isEmpty() && count.skipped == 0
                        finished(text, if (remove) Archives.parts(source) else emptyList())
                    }
                }
                result.onFailure { outcome = ExtractOutcome(false, it.message ?: "Extraction failed") }
            } finally {
                progress = null
            }
        }
    }

    fun cancel() {
        workJob?.cancel()
        outcome = ExtractOutcome(false, "Cancelled")
    }
}
