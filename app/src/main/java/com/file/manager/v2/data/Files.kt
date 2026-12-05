package com.file.manager.v2.data

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Environment
import android.os.storage.StorageManager
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class SortMode(val label: String) {
    Name("Name"),
    Date("Date modified"),
    Size("Size"),
    Type("Type")
}

data class FileItem(
    val file: File,
    val name: String,
    val isDirectory: Boolean,
    val size: Long,
    val modified: Long,
    val childCount: Int
)

enum class VolumeKind { Internal, SdCard, Usb }

data class Volume(val label: String, val root: File, val kind: VolumeKind)

enum class Category(val label: String, val extensions: Set<String>) {
    Images("Images", setOf("jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif")),
    Videos("Videos", setOf("mp4", "mkv", "webm", "3gp", "avi", "mov", "ts")),
    Audio("Audio", setOf("mp3", "m4a", "aac", "wav", "ogg", "flac", "opus", "amr")),
    Documents("Documents", setOf("pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "csv", "md", "epub", "xlc", "xlsm", "odt", "ods", "odp", "rtf")),
    Apps("APKs", setOf("apk", "apks", "xapk")),
    Archives("Archives", setOf("zip", "zipx", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz", "zst", "tzst", "iso", "cab"));

    companion object {
        fun of(file: File): Category? {
            val extension = file.extension.lowercase()
            return entries.firstOrNull { extension in it.extensions }
        }
    }
}

data class StorageIndex(
    val categories: Map<Category, List<FileItem>>,
    val recent: List<FileItem>,
    val large: List<FileItem>
)

object Files {
    private const val LARGE_FILE = 50L * 1024 * 1024

    fun volumes(context: Context): List<Volume> {
        val primary = Environment.getExternalStorageDirectory()
        val manager = context.getSystemService(StorageManager::class.java)
        val mounted = manager.storageVolumes
            .filter { !it.isPrimary && it.state.startsWith(Environment.MEDIA_MOUNTED) }
            .mapNotNull { volume ->
                val folder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    volume.directory
                } else {
                    volume.uuid?.let { File("/storage/$it") }
                }
                folder?.let { removable(it, volume.getDescription(context)) }
            }
        val scoped = context.getExternalFilesDirs(null)
            .filterNotNull()
            .map { File(it.absolutePath.substringBefore("/Android/")) }
            .filter { it.absolutePath != primary.absolutePath }
            .map { removable(it, manager.getStorageVolume(it)?.getDescription(context).orEmpty()) }
        return listOf(Volume("Internal storage", primary, VolumeKind.Internal)) +
            (mounted + scoped).distinctBy { it.root.absolutePath }
    }

    private fun removable(root: File, description: String): Volume {
        val usb = listOf("usb", "otg").any { description.contains(it, ignoreCase = true) } ||
            runCatching {
                File("/proc/mounts").readLines().any { root.name in it && "public:8," in it }
            }.getOrDefault(false)
        return if (usb) {
            Volume("USB OTG (${root.name})", root, VolumeKind.Usb)
        } else {
            Volume("SD card (${root.name})", root, VolumeKind.SdCard)
        }
    }

    fun item(file: File): FileItem {
        val isDirectory = file.isDirectory
        return FileItem(
            file = file,
            name = file.name,
            isDirectory = isDirectory,
            size = if (isDirectory) 0L else file.length(),
            modified = file.lastModified(),
            childCount = if (isDirectory) file.list()?.size ?: 0 else 0
        )
    }

    fun list(directory: File, showHidden: Boolean): List<FileItem> {
        val children = directory.listFiles() ?: throw IOException("Cannot open this folder")
        return children.filter { showHidden || !it.name.startsWith(".") }.map(::item)
    }

    fun sort(items: List<FileItem>, mode: SortMode, descending: Boolean, foldersFirst: Boolean): List<FileItem> {
        val byName = compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        var order: Comparator<FileItem> = when (mode) {
            SortMode.Name -> byName
            SortMode.Date -> compareByDescending<FileItem> { it.modified }.then(byName)
            SortMode.Size -> compareByDescending<FileItem> { it.size }.then(byName)
            SortMode.Type -> compareBy<FileItem> { it.file.extension.lowercase() }.then(byName)
        }
        if (descending) order = order.reversed()
        if (foldersFirst) order = compareByDescending<FileItem> { it.isDirectory }.then(order)
        return items.sortedWith(order)
    }

    fun search(directory: File, query: String, showHidden: Boolean, check: () -> Unit): List<FileItem> =
        walk(directory, showHidden)
            .onEach { check() }
            .filter { it != directory && it.name.contains(query, ignoreCase = true) }
            .take(500)
            .map(::item)
            .toList()

    fun scan(root: File, check: () -> Unit): StorageIndex {
        val categories = Category.entries.associateWith { mutableListOf<FileItem>() }
        val large = mutableListOf<FileItem>()
        walk(root, false).onEach { check() }.filter { it.isFile }.forEach {
            val category = Category.of(it)
            val size = it.length()
            if (category != null || size >= LARGE_FILE) {
                val entry = item(it)
                if (category != null) categories.getValue(category).add(entry)
                if (size >= LARGE_FILE) large.add(entry)
            }
        }
        val sorted = categories.mapValues { entry -> entry.value.sortedByDescending { it.modified } }
        return StorageIndex(
            categories = sorted,
            recent = sorted.values.flatten().sortedByDescending { it.modified }.take(10),
            large = large.sortedByDescending { it.size }
        )
    }

    fun duplicate(sources: List<File>) {
        sources.forEach { source ->
            val parent = source.parentFile ?: throw IOException("Cannot duplicate ${source.name}")
            transfer(listOf(source), parent, move = false)
        }
    }

    fun checksum(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(65536)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    fun readText(file: File): String {
        if (file.length() > 256 * 1024) throw IOException("File is too large to edit")
        val bytes = file.readBytes()
        if (bytes.contains(0)) throw IOException("This is not a text file")
        return runCatching { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() }
            .getOrElse { throw IOException("This is not a UTF-8 text file") }
    }

    fun writeText(file: File, text: String) {
        val temporary = File.createTempFile(".edit", ".tmp", file.parentFile)
        try {
            temporary.writeText(text)
            if (!temporary.renameTo(file)) throw IOException("Cannot save ${file.name}")
        } finally {
            temporary.delete()
        }
    }

    private fun walk(root: File, showHidden: Boolean) = root.walkTopDown().onEnter {
        it == root || ((showHidden || !it.name.startsWith(".")) &&
            !(it.parentFile?.name == "Android" && (it.name == "data" || it.name == "obb")))
    }.filter { showHidden || !it.name.startsWith(".") }

    fun create(parent: File, name: String, folder: Boolean) {
        val target = child(parent, name)
        if (target.exists()) throw IOException("Name already exists")
        val created = if (folder) target.mkdir() else target.createNewFile()
        if (!created) throw IOException("Cannot create $name")
    }

    fun rename(source: File, name: String) {
        if (name == source.name) return
        val target = child(source.parentFile ?: throw IOException("Cannot rename"), name)
        if (target.exists() && !name.equals(source.name, ignoreCase = true)) {
            throw IOException("Name already exists")
        }
        if (!source.renameTo(target)) throw IOException("Cannot rename ${source.name}")
    }

    fun delete(sources: List<File>) {
        sources.forEach {
            if (!it.deleteRecursively()) throw IOException("Cannot delete ${it.name}")
        }
    }

    fun transfer(sources: List<File>, destination: File, move: Boolean) {
        sources.forEach { source ->
            if (!source.exists()) throw IOException("${source.name} no longer exists")
            if (source.isDirectory && isInside(destination, source)) {
                throw IOException("Cannot place a folder inside itself")
            }
            if (move && source.parentFile?.canonicalPath == destination.canonicalPath) return@forEach
            val target = unique(destination, source.name)
            if (move && source.renameTo(target)) return@forEach
            try {
                if (!source.copyRecursively(target)) throw IOException("Cannot copy ${source.name}")
            } catch (error: Exception) {
                target.deleteRecursively()
                throw error
            }
            if (move && !source.deleteRecursively()) throw IOException("Cannot remove ${source.name}")
        }
    }

    fun zip(sources: List<File>, destination: File) {
        val first = sources.firstOrNull() ?: return
        val baseName = if (sources.size == 1) first.nameWithoutExtension.ifEmpty { first.name } else "Archive"
        val target = unique(destination, "$baseName.zip")
        try {
            ZipOutputStream(target.outputStream().buffered()).use { output ->
                sources.forEach { source ->
                    val base = source.parentFile ?: return@forEach
                    source.walkTopDown()
                        .filter { it.absolutePath != target.absolutePath }
                        .forEach { file ->
                            val path = file.relativeTo(base).invariantSeparatorsPath
                            output.putNextEntry(ZipEntry(if (file.isDirectory) "$path/" else path))
                            if (file.isFile) file.inputStream().use { it.copyTo(output) }
                            output.closeEntry()
                        }
                }
            }
        } catch (error: Exception) {
            target.delete()
            throw error
        }
    }

    fun totalSize(file: File): Long = file.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun viewIntent(context: Context, file: File, type: String): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri(context, file), type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    fun share(context: Context, files: List<File>) {
        val uris = ArrayList(files.filter { it.isFile }.map { uri(context, it) })
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND)
                .setType(mimeType(files.first { it.isFile }))
                .putExtra(Intent.EXTRA_STREAM, uris.first())
        } else {
            Intent(Intent.ACTION_SEND_MULTIPLE)
                .setType("*/*")
                .putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share"))
    }

    fun formatSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KB", "MB", "GB", "TB")
        var value = bytes / 1024.0
        var index = 0
        while (value >= 1024 && index < units.lastIndex) {
            value /= 1024
            index++
        }
        return String.format(Locale.US, "%.1f %s", value, units[index])
    }

    fun formatDate(time: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.US).format(Date(time))

    private fun uri(context: Context, file: File) =
        FileProvider.getUriForFile(context, "${context.packageName}.provider", file)

    fun mimeType(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

    private fun child(parent: File, name: String): File {
        if (name.isBlank() || name.contains('/') || name == "." || name == "..") {
            throw IOException("Invalid name")
        }
        return File(parent, name)
    }

    fun isInside(file: File, folder: File): Boolean {
        val path = file.canonicalPath
        val root = folder.canonicalPath
        return path == root || path.startsWith(root + File.separator)
    }

    fun unique(parent: File, name: String): File {
        var target = File(parent, name)
        if (!target.exists()) return target
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var index = 1
        while (target.exists()) {
            target = File(parent, "${name.substring(0, dot)} ($index)${name.substring(dot)}")
            index++
        }
        return target
    }
}
