package com.opensab.app.ui.rides.map

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** The last map style fetched per theme, as text. Blocking IO: callers run it off the main thread. */
class StyleFileCache(private val root: File) {

    fun read(name: String): String? =
        try {
            File(root, "$name.json").takeIf(File::isFile)?.readText()
        } catch (unreadable: IOException) {
            null
        }

    /** Through a temporary file of its own, so two maps saving at once never write the same one. */
    fun write(name: String, style: String) {
        root.mkdirs()
        val temp = File.createTempFile("$name.", ".part", root)
        try {
            temp.writeText(style)
            Files.move(temp.toPath(), File(root, "$name.json").toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            temp.delete()
        }
    }
}
