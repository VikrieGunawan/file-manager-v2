package com.file.manager.v2.data

import java.io.File
import java.io.IOException
import java.util.UUID

data class TrashEntry(val slot: File, val file: File, val origin: File, val deletedAt: Long)

object Trash {
    private const val FOLDER = ".FileManagerTrash"

    fun move(sources: List<File>, volumes: List<Volume>) {
        sources.forEach { source ->
            val volume = volumes.firstOrNull { Files.isInside(source, it.root) }
                ?: throw IOException("Cannot recycle ${source.name}")
            val trash = File(volume.root, FOLDER)
            if (Files.isInside(source, trash)) {
                Files.delete(listOf(source))
                return@forEach
            }
            if (Files.isInside(trash, source)) throw IOException("Cannot recycle ${source.name}")
            val slot = File(trash, UUID.randomUUID().toString())
            val data = File(slot, "data")
            if (!data.mkdirs()) throw IOException("Cannot create recycle bin")
            File(trash, ".nomedia").createNewFile()
            File(slot, "origin").writeText(source.absolutePath)
            if (!source.renameTo(File(data, source.name))) {
                slot.deleteRecursively()
                throw IOException("Cannot recycle ${source.name}")
            }
        }
    }

    fun list(volumes: List<Volume>): List<TrashEntry> =
        volumes.flatMap { File(it.root, FOLDER).listFiles().orEmpty().toList() }
            .mapNotNull { slot ->
                val file = File(slot, "data").listFiles()?.firstOrNull() ?: return@mapNotNull null
                val origin = File(slot, "origin")
                if (!origin.isFile) return@mapNotNull null
                TrashEntry(slot, file, File(origin.readText()), origin.lastModified())
            }
            .sortedByDescending { it.deletedAt }

    fun restore(entry: TrashEntry) {
        val parent = entry.origin.parentFile ?: throw IOException("Cannot restore")
        if (!parent.isDirectory && !parent.mkdirs()) throw IOException("Cannot restore")
        if (!entry.file.renameTo(Files.unique(parent, entry.origin.name))) throw IOException("Cannot restore")
        entry.slot.deleteRecursively()
    }

    fun remove(entries: List<TrashEntry>) = Files.delete(entries.map { it.slot })
}
