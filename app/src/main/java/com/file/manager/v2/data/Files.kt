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

enum class VolumeKind { Internal, SdCard, Usb, Root }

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
        if (!file.canRead() && Access.supports(file)) {
            // Stat per file tidak boleh meruntuhkan seluruh daftar (mis. symlink rusak).
            runCatching { Access.stat(file) }.getOrNull()?.let { entry ->
                return FileItem(
                    file = file,
                    name = entry.name,
                    isDirectory = entry.directory,
                    size = entry.size,
                    modified = entry.modified,
                    childCount = if (entry.directory) -1 else 0
                )
            }
        }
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
        val children = directory.listFiles()
        val restricted = Access.isRestrictedArea(directory) && Access.supports(directory)
        // Di luar /storage (mis. /, /data, /system) java.io hanya melihat sebagian;
        // dengan root selalu pakai listing penuh lewat shell.
        val system = !directory.absolutePath.startsWith("/storage/") && Access.rootAvailable
        if (children != null && !restricted && !system) {
            return children.filter { showHidden || !it.name.startsWith(".") }.map(::item)
        }
        if (Access.supports(directory)) {
            return Access.list(directory)
                .filter { showHidden || !it.name.startsWith(".") }
                .map { entry ->
                    FileItem(
                        file = File(directory, entry.name),
                        name = entry.name,
                        isDirectory = entry.directory,
                        size = entry.size,
                        modified = entry.modified,
                        childCount = if (entry.directory) -1 else 0
                    )
                }
        }
        if (children == null) throw IOException("Cannot open this folder")
        return emptyList()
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
        if (!file.canRead() && Access.supports(file)) return Access.checksum(file)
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

    private val textExtensions = setOf(
        "txt", "text", "md", "markdown", "mdown", "mkd", "log", "sh", "bash", "zsh", "ksh", "fish",
        "kt", "kts", "java", "js", "jsx", "tsx", "json", "json5", "geojson", "xml", "html", "htm",
        "xhtml", "css", "scss", "less", "py", "pyw", "rb", "go", "rs", "c", "h", "cpp", "cc",
        "cxx", "hpp", "cs", "swift", "m", "mm", "php", "sql", "ini", "cfg", "conf", "config",
        "properties", "prop", "env", "yml", "yaml", "toml", "gradle", "groovy", "bat", "cmd",
        "ps1", "psm1", "smali", "csv", "tsv", "svg", "srt", "vtt", "ass", "ssa", "lrc", "nfo",
        "list", "url", "desktop", "service", "lock", "pro", "aidl", "dtd", "xsl", "xslt",
        "plist", "htaccess", "gitignore", "gitattributes", "gitmodules", "cnf", "pl", "pm",
        "lua", "vim", "r", "jl", "dart", "scala", "clj", "edn", "ex", "exs", "erl", "hs", "ml",
        "fs", "fsx", "vb", "pas", "asm", "s", "ino", "tcl", "awk", "sed", "hcl", "tf", "tfvars",
        "nix", "reg", "m3u", "m3u8", "pls"
    )

    private val binaryExtensions = setOf(
        "apk", "apks", "xapk", "aab", "jar", "dex", "so", "bin", "exe", "dll", "msi", "deb",
        "rpm", "zip", "zipx", "rar", "7z", "tar", "gz", "tgz", "bz2", "tbz2", "xz", "txz",
        "zst", "tzst", "iso", "cab", "img", "pdf", "doc", "docx", "dot", "xls", "xlsx", "xlsm",
        "xlc", "odt", "ods", "odp", "ppt", "pptx", "epub", "mobi", "azw", "azw3", "db",
        "sqlite", "sqlite3", "keystore", "jks", "p12", "class", "tflite", "woff", "woff2",
        "ttf", "otf", "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
        "ico", "tif", "tiff", "psd", "mp3", "m4a", "aac", "wav", "ogg", "oga", "flac", "opus",
        "amr", "wma", "mid", "midi", "mp4", "m4v", "mkv", "webm", "3gp", "3g2", "avi", "mov",
        "mpg", "mpeg", "m2ts", "wmv", "flv", "vob", "ts"
    )

    fun isEditableText(file: File): Boolean {
        if (file.isDirectory || file.length() > 256 * 1024) return false
        val extension = file.extension.lowercase()
        if (extension in textExtensions) return true
        if (extension in binaryExtensions) return false
        val mime = mimeType(file)
        if (mime != "*/*") return mime.startsWith("text/")
        if (!file.canRead() && Access.supports(file)) {
            // Privileged file: judge by its content.
            return runCatching {
                val entry = Access.stat(file)
                entry != null && entry.size <= 256 * 1024 && !Access.read(file, 8192).contains(0)
            }.getOrDefault(false)
        }
        // Unknown type: editable only when the content looks like plain text.
        return runCatching {
            file.inputStream().use { input ->
                val head = ByteArray(8192)
                var read = 0
                while (read < head.size) {
                    val count = input.read(head, read, head.size - read)
                    if (count < 0) break
                    read += count
                }
                read == 0 || !head.copyOfRange(0, read).contains(0)
            }
        }.getOrDefault(false)
    }

    fun readText(file: File): String {
        if (!file.canRead() && Access.supports(file)) {
            val entry = Access.stat(file) ?: throw IOException("File was not found")
            if (entry.size > 256 * 1024) throw IOException("File is too large to edit")
            val bytes = Access.read(file, entry.size)
            if (bytes.contains(0)) throw IOException("This is not a text file")
            return runCatching { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() }
                .getOrElse { throw IOException("This is not a UTF-8 text file") }
        }
        if (file.length() > 256 * 1024) throw IOException("File is too large to edit")
        val bytes = file.readBytes()
        if (bytes.contains(0)) throw IOException("This is not a text file")
        return runCatching { Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString() }
            .getOrElse { throw IOException("This is not a UTF-8 text file") }
    }

    fun writeText(file: File, text: String) {
        val parent = file.parentFile
        if (!file.canWrite() && parent != null && !parent.canWrite() && Access.supports(file)) {
            Access.write(file, text.toByteArray(Charsets.UTF_8))
            return
        }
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
        if (taken(target)) throw IOException("Name already exists")
        val created = if (folder) target.mkdir() else target.createNewFile()
        if (!created) {
            if (Access.supports(parent)) {
                if (folder) Access.mkdir(target) else Access.create(target)
            } else {
                throw IOException("Cannot create $name")
            }
        }
    }

    fun rename(source: File, name: String) {
        if (name == source.name) return
        val target = child(source.parentFile ?: throw IOException("Cannot rename"), name)
        if (taken(target) && !name.equals(source.name, ignoreCase = true)) {
            throw IOException("Name already exists")
        }
        if (!source.renameTo(target)) {
            if (Access.supports(source)) Access.move(source, target)
            else throw IOException("Cannot rename ${source.name}")
        }
    }

    fun delete(sources: List<File>) {
        sources.forEach {
            if (!it.deleteRecursively()) {
                if (Access.supports(it)) Access.delete(it) else throw IOException("Cannot delete ${it.name}")
            }
        }
    }

    fun transfer(sources: List<File>, destination: File, move: Boolean) {
        sources.forEach { source ->
            if (!existsAnywhere(source)) throw IOException("${source.name} no longer exists")
            if (source.isDirectory && isInside(destination, source)) {
                throw IOException("Cannot place a folder inside itself")
            }
            if (move && source.parentFile?.canonicalPath == destination.canonicalPath) return@forEach
            val target = unique(destination, source.name)
            if (move && (source.renameTo(target) ||
                    (Access.supports(source) && runCatching { Access.move(source, target) }.isSuccess))
            ) return@forEach
            try {
                if (!source.copyRecursively(target)) throw IOException("Cannot copy ${source.name}")
            } catch (error: Exception) {
                target.deleteRecursively()
                if (Access.supports(source) || Access.supports(target)) {
                    Access.copy(source, target)
                } else {
                    throw error
                }
            }
            if (move && !source.deleteRecursively()) {
                if (Access.supports(source)) Access.delete(source)
                else throw IOException("Cannot remove ${source.name}")
            }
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

    fun totalSize(file: File): Long {
        if (!file.canRead() && Access.supports(file)) return Access.totalSize(file)
        return file.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    fun viewIntent(context: Context, file: File, type: String): Intent =
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri(context, file), type)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Like viewIntent, but unreadable Shizuku/root files are copied to the cache first. */
    fun openIntent(context: Context, file: File, type: String): Intent =
        viewIntent(context, readable(context, file), type)

    private fun readable(context: Context, file: File): File {
        if (file.canRead()) return file
        if (!Access.supports(file)) return file
        val entry = Access.stat(file) ?: return file
        if (entry.size > 256L * 1024 * 1024) throw IOException("File is too large to open here")
        val directory = File(context.cacheDir, "shared")
        if (!directory.exists()) directory.mkdirs()
        val copy = File(directory, file.name)
        if (Access.rootAvailable) Access.shellCopy(file, copy)
        else copy.writeBytes(Access.read(file, entry.size))
        return copy
    }

    fun share(context: Context, files: List<File>) {
        val shareable = files.filter { it.isFile || (!it.canRead() && Access.supports(it)) }
        val uris = ArrayList(shareable.map { uri(context, readable(context, it)) })
        if (uris.isEmpty()) return
        val intent = if (uris.size == 1) {
            Intent(Intent.ACTION_SEND)
                .setType(mimeType(shareable.first()))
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
        val path = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        val root = runCatching { folder.canonicalPath }.getOrDefault(folder.absolutePath)
        return path == root || path.startsWith(root + File.separator)
    }

    fun unique(parent: File, name: String): File {
        var target = File(parent, name)
        if (!taken(target)) return target
        val dot = name.lastIndexOf('.').takeIf { it > 0 } ?: name.length
        var index = 1
        while (taken(target)) {
            target = File(parent, "${name.substring(0, dot)} ($index)${name.substring(dot)}")
            index++
        }
        return target
    }

    private fun taken(target: File): Boolean {
        if (target.exists()) return true
        val parent = target.parentFile ?: return false
        if (parent.canRead()) return false
        return Access.supports(target) && runCatching { Access.stat(target) != null }.getOrDefault(false)
    }

    private fun existsAnywhere(file: File): Boolean {
        if (file.exists()) return true
        val parent = file.parentFile ?: return false
        if (parent.canRead() || !Access.supports(file)) return false
        return runCatching { Access.stat(file) != null }.getOrDefault(false)
    }
}
