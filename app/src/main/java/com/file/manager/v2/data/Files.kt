package com.file.manager.v2.data

import android.content.Context
import android.content.Intent
import android.os.Environment
import android.webkit.MimeTypeMap
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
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

data class Volume(val label: String, val root: File)

object Files {
    fun volumes(context: Context): List<Volume> {
        val primary = Environment.getExternalStorageDirectory()
        val others = context.getExternalFilesDirs(null)
            .filterNotNull()
            .map { File(it.absolutePath.substringBefore("/Android/")) }
            .filter { it.absolutePath != primary.absolutePath }
        return listOf(Volume("Internal storage", primary)) +
            others.map { Volume("SD card (${it.name})", it) }
    }

    fun list(directory: File, showHidden: Boolean, sort: SortMode): List<FileItem> {
        val children = directory.listFiles() ?: throw IOException("Cannot open this folder")
        val items = children
            .filter { showHidden || !it.name.startsWith(".") }
            .map {
                val isDirectory = it.isDirectory
                FileItem(
                    file = it,
                    name = it.name,
                    isDirectory = isDirectory,
                    size = if (isDirectory) 0L else it.length(),
                    modified = it.lastModified(),
                    childCount = if (isDirectory) it.list()?.size ?: 0 else 0
                )
            }
        val byName = compareBy<FileItem, String>(String.CASE_INSENSITIVE_ORDER) { it.name }
        val order = when (sort) {
            SortMode.Name -> byName
            SortMode.Date -> compareByDescending<FileItem> { it.modified }.then(byName)
            SortMode.Size -> compareByDescending<FileItem> { it.size }.then(byName)
            SortMode.Type -> compareBy<FileItem> { it.file.extension.lowercase() }.then(byName)
        }
        return items.sortedWith(compareByDescending<FileItem> { it.isDirectory }.then(order))
    }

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

    fun unzip(archive: File, destination: File) {
        val target = unique(destination, archive.nameWithoutExtension.ifEmpty { "Extracted" })
        if (!target.mkdirs()) throw IOException("Cannot create ${target.name}")
        try {
            ZipInputStream(archive.inputStream().buffered()).use { input ->
                var count = 0
                while (true) {
                    val entry = input.nextEntry ?: break
                    val output = File(target, entry.name)
                    if (!isInside(output, target)) throw IOException("Unsafe archive entry")
                    if (entry.isDirectory) {
                        output.mkdirs()
                    } else {
                        output.parentFile?.mkdirs()
                        output.outputStream().use { input.copyTo(it) }
                    }
                    count++
                }
                if (count == 0) throw IOException("Archive is empty or invalid")
            }
        } catch (error: Exception) {
            target.deleteRecursively()
            throw error
        }
    }

    fun totalSize(file: File): Long = file.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun open(context: Context, file: File) {
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri(context, file), mimeType(file))
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Open with"))
    }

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

    private fun mimeType(file: File): String =
        MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase()) ?: "*/*"

    private fun child(parent: File, name: String): File {
        if (name.isBlank() || name.contains('/') || name == "." || name == "..") {
            throw IOException("Invalid name")
        }
        return File(parent, name)
    }

    private fun isInside(file: File, folder: File): Boolean {
        val path = file.canonicalPath
        val root = folder.canonicalPath
        return path == root || path.startsWith(root + File.separator)
    }

    private fun unique(parent: File, name: String): File {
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
