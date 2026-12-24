package com.example.service

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.ZipException
import java.util.zip.ZipFile

/** Legacy Milestone.photoPaths uses comma-separated local photo keys. */
internal fun milestonePhotoKeys(value: String): List<String> =
    value.split(',').map(String::trim).filter(String::isNotEmpty)

/** Inventory of a legacy export, not an integrity receipt or a restore authorization. */
internal data class LegacyBackupSummary(
    val full: Boolean,
    val profilePresent: Boolean,
    val logs: Int,
    val routines: Int,
    val milestones: Int,
    val growthRecords: Int,
    val photosIndexed: Int,
    val photoFilesPresent: Int,
    val bundledWithoutFile: Int = 0,
    val missingPhotoFiles: Int = 0,
)

internal enum class BackupPreviewProblem { UNRECOGNIZED, DAMAGED, TOO_LARGE, UNREADABLE }

internal class BackupPreviewException(val problem: BackupPreviewProblem) : Exception()

internal object LegacyBackupInspector {
    private const val MAX_ARCHIVE_BYTES = 128L * 1024 * 1024
    private const val MAX_UNCOMPRESSED_BYTES = 256L * 1024 * 1024
    private const val MAX_JSON_BYTES = 4L * 1024 * 1024
    private const val MAX_PHOTO_BYTES = 24L * 1024 * 1024
    private const val MAX_ENTRIES = 4_096

    private val arrays = mapOf(
        "data/logs.json" to "totalLogs",
        "data/routines.json" to "totalRoutines",
        "data/milestones.json" to "totalMilestones",
        "data/growth_records.json" to "totalGrowthRecords",
        "data/photos_index.json" to "totalPhotos"
    )
    private val textPaths = arrays.keys + setOf("manifest.json", "data/profile.json", "LEGGIMI.txt")
    private val photoPath = Regex("""photos/[a-zA-Z0-9_-]{1,160}\.jpg""")

    /** Reads one bounded private scratch copy; never extracts entries or accesses app data. */
    fun inspect(
        input: InputStream,
        cacheDir: File,
        checkActive: () -> Unit = {}
    ): LegacyBackupSummary {
        val file = File.createTempFile("backup-preview-", ".zip", cacheDir)
        try {
            file.outputStream().use { output ->
                val buffer = ByteArray(16 * 1024)
                var total = 0L
                while (true) {
                    checkActive()
                    val count = input.read(buffer)
                    if (count == -1) break
                    if (count == 0) fail(BackupPreviewProblem.UNREADABLE)
                    total += count
                    if (total > MAX_ARCHIVE_BYTES) fail(BackupPreviewProblem.TOO_LARGE)
                    output.write(buffer, 0, count)
                }
            }
            return try {
                inspectZip(file, checkActive)
            } catch (_: ZipException) {
                fail(BackupPreviewProblem.DAMAGED)
            } catch (_: java.nio.charset.CharacterCodingException) {
                fail(BackupPreviewProblem.DAMAGED)
            } catch (_: JSONException) {
                fail(BackupPreviewProblem.DAMAGED)
            }
        } finally {
            file.delete()
        }
    }

    private fun inspectZip(file: File, checkActive: () -> Unit): LegacyBackupSummary =
        ZipFile(file).use { zip ->
            if (zip.size() > MAX_ENTRIES) fail(BackupPreviewProblem.TOO_LARGE)
            val manifestEntry = zip.getEntry("manifest.json")
                ?: fail(BackupPreviewProblem.UNRECOGNIZED)
            if (manifestEntry.size !in 0..MAX_JSON_BYTES) fail(BackupPreviewProblem.TOO_LARGE)
            val manifest = JSONObject(
                readText(zip, manifestEntry, checkActive)
            )
            if (manifest.opt("app") != "GenitoriAI" || manifest.opt("version") != "1.0.0") {
                fail(BackupPreviewProblem.UNRECOGNIZED)
            }
            val full = when (manifest.opt("type")) {
                "full" -> true
                "light" -> false
                else -> fail(BackupPreviewProblem.UNRECOGNIZED)
            }
            val seen = mutableSetOf<String>()
            val files = mutableSetOf<String>()
            val counts = mutableMapOf<String, Int>()
            val photoReferences = mutableSetOf<String>()
            var total = 0L
            val entries = zip.entries()
            while (entries.hasMoreElements()) {
                checkActive()
                val entry = entries.nextElement()
                val name = entry.name
                if (!seen.add(name)) fail(BackupPreviewProblem.DAMAGED)
                if (name !in textPaths && !photoPath.matches(name)) {
                    fail(BackupPreviewProblem.DAMAGED)
                }
                val perEntryLimit = if (name in textPaths) MAX_JSON_BYTES else MAX_PHOTO_BYTES
                if (entry.size !in 0..perEntryLimit) fail(BackupPreviewProblem.TOO_LARGE)
                total += entry.size
                if (total > MAX_UNCOMPRESSED_BYTES) fail(BackupPreviewProblem.TOO_LARGE)

                when {
                    name in arrays -> {
                        val records = JSONArray(readText(zip, entry, checkActive))
                        if (manifest.opt(arrays.getValue(name)) != records.length()) {
                            fail(BackupPreviewProblem.DAMAGED)
                        }
                        val ids = mutableSetOf<Long>()
                        for (i in 0 until records.length()) {
                            checkActive()
                            val row = records.getJSONObject(i)
                            val id = when (val value = row.opt("id")) {
                                is Int -> value.toLong()
                                is Long -> value
                                else -> fail(BackupPreviewProblem.DAMAGED)
                            }
                            if (id <= 0 || !ids.add(id)) fail(BackupPreviewProblem.DAMAGED)
                            if (name == "data/photos_index.json") {
                                val key = row.opt("localPath") as? String
                                    ?: fail(BackupPreviewProblem.DAMAGED)
                                val path = "photos/$key.jpg"
                                if (!photoPath.matches(path)) fail(BackupPreviewProblem.DAMAGED)
                                photoReferences.add(path)
                            } else if (full && name == "data/milestones.json") {
                                val value = if (row.has("photoPaths")) {
                                    row.opt("photoPaths") as? String ?: fail(BackupPreviewProblem.DAMAGED)
                                } else {
                                    ""
                                }
                                for (key in milestonePhotoKeys(value)) {
                                    val path = "photos/$key.jpg"
                                    if (!photoPath.matches(path)) fail(BackupPreviewProblem.DAMAGED)
                                    photoReferences.add(path)
                                }
                            }
                        }
                        counts[name] = records.length()
                    }
                    name == "data/profile.json" -> JSONObject(readText(zip, entry, checkActive))
                    name == "manifest.json" -> Unit // Already checked before listing contents.
                    name in textPaths -> readEntry(zip, entry, checkActive)
                    else -> {
                        if (!full || entry.size == 0L) fail(BackupPreviewProblem.DAMAGED)
                        readEntry(zip, entry, checkActive)
                        files.add(name)
                    }
                }
            }
            if (counts.keys != arrays.keys || !photoReferences.containsAll(files)) {
                fail(BackupPreviewProblem.DAMAGED)
            }
            // Optional in newly exported legacy-format archives. A declaration may
            // describe only the exact bundled drawables, never arbitrary missing photos.
            val bundled = mutableSetOf<String>()
            if (manifest.has("bundledPhotoKeysWithoutFile")) {
                val keys = manifest.opt("bundledPhotoKeysWithoutFile") as? JSONArray
                    ?: fail(BackupPreviewProblem.DAMAGED)
                if ((!full && keys.length() != 0) || keys.length() > bundledPhotoKeys.size) {
                    fail(BackupPreviewProblem.DAMAGED)
                }
                for (i in 0 until keys.length()) {
                    val key = keys.opt(i) as? String ?: fail(BackupPreviewProblem.DAMAGED)
                    val path = "photos/$key.jpg"
                    if (key !in bundledPhotoKeys || path !in photoReferences ||
                        path in files || !bundled.add(path)
                    ) {
                        fail(BackupPreviewProblem.DAMAGED)
                    }
                }
            }
            LegacyBackupSummary(
                full = full,
                profilePresent = "data/profile.json" in seen,
                logs = counts.getValue("data/logs.json"),
                routines = counts.getValue("data/routines.json"),
                milestones = counts.getValue("data/milestones.json"),
                growthRecords = counts.getValue("data/growth_records.json"),
                photosIndexed = counts.getValue("data/photos_index.json"),
                photoFilesPresent = files.size,
                bundledWithoutFile = bundled.size,
                missingPhotoFiles = if (full) (photoReferences - files - bundled).size else 0,
            )
        }

    private fun readText(zip: ZipFile, entry: java.util.zip.ZipEntry, checkActive: () -> Unit): String {
        val output = ByteArrayOutputStream()
        readEntry(zip, entry, checkActive, output)
        return output.toByteArray().decodeToString(throwOnInvalidSequence = true)
    }

    private fun readEntry(
        zip: ZipFile,
        entry: java.util.zip.ZipEntry,
        checkActive: () -> Unit,
        output: ByteArrayOutputStream? = null
    ) {
        val crc = CRC32()
        var bytes = 0L
        zip.getInputStream(entry).use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                checkActive()
                val count = input.read(buffer)
                if (count == -1) break
                if (count == 0) fail(BackupPreviewProblem.DAMAGED)
                bytes += count
                if (bytes > entry.size) fail(BackupPreviewProblem.DAMAGED)
                crc.update(buffer, 0, count)
                output?.write(buffer, 0, count)
            }
        }
        if (bytes != entry.size || crc.value != entry.crc) fail(BackupPreviewProblem.DAMAGED)
    }

    private fun fail(problem: BackupPreviewProblem): Nothing = throw BackupPreviewException(problem)
}
