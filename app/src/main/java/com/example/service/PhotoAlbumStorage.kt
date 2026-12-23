package com.example.service

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.util.UUID
import java.util.concurrent.CancellationException

// Historical demo keys, kept solely for compatibility with existing archives.
internal val bundledPhotoKeys = setOf("baby_smiling", "baby_sleeping", "baby_playing")

/** App-private originals only; the caller owns the database index and URI grant. */
internal object PhotoAlbumStorage {
    private val keyPattern = Regex("[a-zA-Z0-9_-]{1,160}")
    private val importedPattern = Regex("import_[0-9a-f]{32}")
    private const val MAX_BYTES = 16L * 1024 * 1024

    fun existingPhoto(directory: File, key: String): File? {
        if (!keyPattern.matches(key) || key in bundledPhotoKeys) return null
        return runCatching {
            val root = directory.canonicalFile
            val candidate = File(root, "$key.jpg")
            candidate.takeIf { it.canonicalFile == it && it.isFile && it.length() > 0 }
        }.getOrNull()
    }

    fun isImported(key: String) = importedPattern.matches(key)

    enum class DeleteResult {
        DELETED, INDEX_UNCONFIRMED, INDEX_REMOVED_FILE_RETAINED,
        INDEX_REMOVED_SHARED, INDEX_REMOVED_LEGACY
    }

    /**
     * No irreversible file deletion before the index removal is confirmed.
     * A failed reference check or unlink is explicitly reported, never retried blindly.
     * The caller serializes access with other photo writes.
     */
    suspend fun removeIndexedPhoto(
        key: String,
        deleteIndexConfirmed: suspend () -> Boolean,
        stillReferenced: suspend () -> Boolean,
        unlink: () -> Boolean,
    ): DeleteResult {
        val confirmed = try {
            deleteIndexConfirmed()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        if (!confirmed) return DeleteResult.INDEX_UNCONFIRMED
        if (!isImported(key)) return DeleteResult.INDEX_REMOVED_LEGACY

        return try {
            if (stillReferenced()) DeleteResult.INDEX_REMOVED_SHARED
            else if (unlink()) DeleteResult.DELETED
            else DeleteResult.INDEX_REMOVED_FILE_RETAINED
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            DeleteResult.INDEX_REMOVED_FILE_RETAINED
        }
    }

    /** Fail closed on ambiguous filesystem state; never follow a link outside the album. */
    fun unlinkImported(directory: File, key: String): Boolean {
        if (!isImported(key)) return false
        return runCatching {
            val root = directory.canonicalFile
            val file = File(root, "$key.jpg")
            val names = root.list() ?: return@runCatching false
            if (file.name !in names) return@runCatching true
            file.canonicalFile == file && file.isFile && file.delete()
        }.getOrDefault(false)
    }

    /** Stages bounded bytes, validates the completed JPEG, and never overwrites a file. */
    fun importJpeg(
        directory: File,
        input: InputStream,
        checkActive: () -> Unit,
        validateImage: (File) -> Boolean,
    ): String {
        if (!directory.isDirectory && !directory.mkdirs() && !directory.isDirectory) {
            throw IOException("Cartella foto non disponibile.")
        }
        val root = directory.canonicalFile
        val stage = File.createTempFile("photo_", ".part", root)
        val key = "import_" + UUID.randomUUID().toString().replace("-", "")
        val destination = File(root, "$key.jpg")
        try {
            FileOutputStream(stage).use { output ->
                val buffer = ByteArray(32 * 1024)
                var total = 0L
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    if (count == 0) throw IOException("Sorgente foto non leggibile.")
                    total += count
                    if (total > MAX_BYTES) throw IOException("La foto supera 16 MB.")
                    output.write(buffer, 0, count)
                }
                output.fd.sync()
            }
            if (!hasJpegBoundaries(stage) || !validateImage(stage)) {
                throw IOException("Immagine JPEG non valida o non supportata.")
            }
            checkActive()
            if (destination.exists() || !stage.renameTo(destination)) {
                throw IOException("Impossibile salvare la foto.")
            }
            return key
        } finally {
            stage.delete()
        }
    }

    private fun hasJpegBoundaries(file: File): Boolean = RandomAccessFile(file, "r").use { input ->
        if (input.length() < 4 || input.readUnsignedShort() != 0xffd8) return@use false
        input.seek(input.length() - 2)
        input.readUnsignedShort() == 0xffd9
    }
}
