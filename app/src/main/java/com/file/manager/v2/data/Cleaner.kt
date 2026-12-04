package com.file.manager.v2.data

import java.io.File

enum class JunkType(val label: String, val summary: String) {
    Temporary("Temporary files", "Partial downloads and temp files older than one hour"),
    EmptyFolders("Empty folders", "Folders without any content"),
    Packages("APK files", "Installation packages in storage")
}

object Cleaner {
    private const val RECENT = 60L * 60 * 1000
    private val temporary = setOf("tmp", "temp", "part", "partial", "crdownload")
    private val standard = setOf(
        "Alarms", "Android", "Audiobooks", "DCIM", "Documents", "Download",
        "Movies", "Music", "Notifications", "Pictures", "Podcasts", "Recordings", "Ringtones"
    )

    fun scan(volumes: List<Volume>, check: () -> Unit): Map<JunkType, List<FileItem>> {
        val found = JunkType.entries.associateWith { mutableListOf<FileItem>() }
        volumes.forEach { volume ->
            val android = File(volume.root, "Android")
            volume.root.walkTopDown()
                .onEnter { it == volume.root || (it != android && !it.name.startsWith(".")) }
                .forEach { file ->
                    check()
                    if (file != volume.root && !file.name.startsWith(".")) {
                        val type = JunkType.entries.firstOrNull { matches(it, file, volumes) }
                        if (type != null) found.getValue(type).add(Files.item(file))
                    }
                }
        }
        return found
    }

    fun matches(type: JunkType, file: File, volumes: List<Volume>): Boolean = when (type) {
        JunkType.Temporary -> file.isFile &&
            (file.extension.lowercase() in temporary || file.name.equals("thumbs.db", ignoreCase = true)) &&
            System.currentTimeMillis() - file.lastModified() > RECENT
        JunkType.EmptyFolders -> file.isDirectory && file.list()?.isEmpty() == true &&
            !(file.name in standard && volumes.any { it.root == file.parentFile })
        JunkType.Packages -> file.isFile && file.extension.equals("apk", ignoreCase = true)
    }
}
