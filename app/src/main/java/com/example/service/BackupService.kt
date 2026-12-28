package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.example.data.BabyDao
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream


object BackupService {

    private val photoKey = Regex("[a-zA-Z0-9_-]{1,160}")

    fun getPhotosFolderSize(context: Context): String {
        return try {
            val photosDir = File(context.filesDir, "photos")
            if (!photosDir.exists()) return "0 MB"
            var totalBytes: Long = 0
            photosDir.listFiles()?.forEach { file ->
                if (file.isFile) {
                    totalBytes += file.length()
                }
            }
            if (totalBytes < 1024) return "$totalBytes B"
            if (totalBytes < 1024 * 1024) {
                return String.format(Locale.US, "%.1f KB", totalBytes / 1024.0)
            }
            String.format(Locale.US, "%.1f MB", totalBytes / (1024.0 * 1024.0))
        } catch (e: Exception) {
            "N/D"
        }
    }

    suspend fun createBackup(
        context: Context,
        babyDao: BabyDao,
        babyName: String,
        includePhotos: Boolean
    ): File {
        val now = Date()
        val timestamp = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.ROOT).format(now)
        val backupPrefix = if (includePhotos) "GenitoriAI_Backup" else "GenitoriAI_Light"
        val backupDir = File(context.cacheDir, "genitoriai_backups")
        if (!backupDir.isDirectory && !backupDir.mkdirs() && !backupDir.isDirectory) {
            throw IOException("Cartella backup non disponibile.")
        }
        // Never put profile names in paths or reuse a previous export at the same second.
        val snapshot = babyDao.readBackupSnapshot()
        val profile = snapshot.profile
        val logs = snapshot.logs
        val routines = snapshot.routines
        val milestones = snapshot.milestones
        val growthRecords = snapshot.growthRecords
        val photos = snapshot.photos
        val exportedBabyName = profile?.name ?: babyName
        if (photos.any { !photoKey.matches(it.localPath) }) {
            throw IOException("Indice delle foto non valido.")
        }
        // A retained milestone photo can outlive its final album index row.
        // Full export follows both references without inventing photo rows.
        val milestoneKeys = if (includePhotos) milestones.flatMap { milestonePhotoKeys(it.photoPaths) } else emptyList()
        val uniquePhotoKeys = (photos.map { it.localPath } + milestoneKeys).distinct()
        if (includePhotos && uniquePhotoKeys.any { !photoKey.matches(it) }) {
            throw IOException("Riferimento foto dei ricordi non valido.")
        }
        val filesRoot = context.filesDir.canonicalFile
        val photosDir = File(filesRoot, "photos")
        val photoNames = if (includePhotos && uniquePhotoKeys.isNotEmpty()) {
            if (photosDir.canonicalFile != photosDir) {
                throw IOException("Cartella foto non valida.")
            }
            if (photosDir.isDirectory) {
                photosDir.list()?.toSet() ?: throw IOException("Cartella foto non leggibile.")
            } else {
                // A dangling link or an unexpected file is not proof of absence.
                val rootNames = filesRoot.list() ?: throw IOException("Cartella dati non leggibile.")
                if ("photos" in rootNames) throw IOException("Cartella foto non valida.")
                emptySet()
            }
        } else {
            emptySet()
        }
        val bundledWithoutFile = if (includePhotos) {
            uniquePhotoKeys.filter { it in bundledPhotoKeys && "$it.jpg" !in photoNames }.toSet()
        } else {
            emptySet()
        }
        val coroutine = currentCoroutineContext()
        coroutine.ensureActive()
        val staging = File.createTempFile("${backupPrefix}_${timestamp}_", ".part", backupDir)
        val zipFile = File(backupDir, staging.name.removeSuffix(".part") + ".zip")
        try {
            ZipOutputStream(FileOutputStream(staging)).use { zos ->
                // 2. manifest.json
                val manifest = JSONObject().apply {
                    put("app", "GenitoriAI")
                    put("babyName", exportedBabyName)
                    put("exportDate", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).format(now))
                    put("type", if (includePhotos) "full" else "light")
                    put("version", "1.0.0")
                    put("totalLogs", logs.size)
                    put("totalRoutines", routines.size)
                    put("totalMilestones", milestones.size)
                    put("totalGrowthRecords", growthRecords.size)
                    put("totalPhotos", photos.size)
                    put("bundledPhotoKeysWithoutFile", JSONArray().apply {
                        bundledWithoutFile.sorted().forEach { put(it) }
                    })
                }
                addTextToZip(zos, "manifest.json", manifest.toString(2))

                // 3. profile.json
                if (profile != null) {
                    val profileObj = JSONObject().apply {
                        put("id", profile.id)
                        put("name", profile.name)
                        put("birthDateTimestamp", profile.birthDateTimestamp)
                        put("feedingType", profile.feedingType)
                        put("isMale", profile.isMale)
                    }
                    addTextToZip(zos, "data/profile.json", profileObj.toString(2))
                }

                // 4. logs.json
                val logsArr = JSONArray()
                logs.forEach { log ->
                        coroutine.ensureActive()
                    val obj = JSONObject().apply {
                        put("id", log.id)
                        put("type", log.type)
                        put("timestamp", log.timestamp)
                        put("quantityMl", log.quantityMl)
                        put("durationMins", log.durationMins)
                        put("diaperStatus", log.diaperStatus)
                        put("diaperColor", log.diaperColor)
                        put("diaperNotes", log.diaperNotes)
                        put("aiAnalysisText", log.aiAnalysisText)
                        put("aiConfidence", log.aiConfidence)
                        put("isAiAnalyzed", log.isAiAnalyzed)
                        put("feedType", log.feedType)
                        put("pappaType", log.pappaType)
                        put("sleepEndTime", log.sleepEndTime ?: JSONObject.NULL)
                        put("isSleepActive", log.isSleepActive)
                    }
                    logsArr.put(obj)
                }
                addTextToZip(zos, "data/logs.json", logsArr.toString(2))

                // 5. routines.json
                val routinesArr = JSONArray()
                routines.forEach { r ->
                        coroutine.ensureActive()
                    val obj = JSONObject().apply {
                        put("id", r.id)
                        put("time", r.time)
                        put("label", r.label)
                        put("type", r.type)
                    }
                    routinesArr.put(obj)
                }
                addTextToZip(zos, "data/routines.json", routinesArr.toString(2))

                // 6. milestones.json
                val milestonesArr = JSONArray()
                milestones.forEach { m ->
                        coroutine.ensureActive()
                    val obj = JSONObject().apply {
                        put("id", m.id)
                        put("title", m.title)
                        put("description", m.description ?: JSONObject.NULL)
                        put("timestamp", m.timestamp)
                        put("category", m.category)
                        put("photoPaths", m.photoPaths)
                        put("weightKg", m.weightKg ?: JSONObject.NULL)
                        put("heightCm", m.heightCm ?: JSONObject.NULL)
                        put("isAiSuggested", m.isAiSuggested)
                    }
                    milestonesArr.put(obj)
                }
                addTextToZip(zos, "data/milestones.json", milestonesArr.toString(2))

                // 7. growth_records.json
                val growthArr = JSONArray()
                growthRecords.forEach { g ->
                        coroutine.ensureActive()
                    val obj = JSONObject().apply {
                        put("id", g.id)
                        put("timestamp", g.timestamp)
                        put("weightKg", g.weightKg)
                        put("heightCm", g.heightCm)
                        put("headCircumferenceCm", g.headCircumferenceCm)
                        put("note", g.note ?: JSONObject.NULL)
                    }
                    growthArr.put(obj)
                }
                addTextToZip(zos, "data/growth_records.json", growthArr.toString(2))

                // 8. photos_index.json
                val photosArr = JSONArray()
                photos.forEach { p ->
                        coroutine.ensureActive()
                    val obj = JSONObject().apply {
                        put("id", p.id)
                        put("localPath", p.localPath)
                        put("timestamp", p.timestamp)
                        put("caption", p.caption ?: JSONObject.NULL)
                        put("milestoneId", p.milestoneId ?: JSONObject.NULL)
                        put("tag", p.tag)
                    }
                    photosArr.put(obj)
                }
                addTextToZip(zos, "data/photos_index.json", photosArr.toString(2))

                // 9. Raw Photos. Full exports must preserve album and milestone references.
                if (includePhotos) {
                    uniquePhotoKeys.filterNot { it in bundledWithoutFile }.forEach { localPath ->
                        coroutine.ensureActive()
                        val photoFile = File(photosDir, "$localPath.jpg")
                        if (photoFile.canonicalFile != photoFile ||
                            !photoFile.isFile || photoFile.length() == 0L
                        ) {
                            throw IOException("Una foto è mancante o illeggibile. Puoi esportare i soli dati di testo.")
                        }
                        addFileToZip(zos, "photos/$localPath.jpg", photoFile) { coroutine.ensureActive() }
                    }
                }

                // 10. LEGGIMI.txt
                val readme = """
                    ===========================================
                    🍼  GenitoriAI — Backup Android
                    ===========================================

                    Nome bambino: $exportedBabyName
                    Data esportazione: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALIAN).format(now)}

                    Contenuto dell'archivio:
                      - manifest.json           -> Metadati del backup
                      - data/profile.json       -> Profilo bambino
                      - data/logs.json          -> Registri attività pappe, nanne e cambi
                      - data/routines.json      -> Routine programmate
                      - data/milestones.json    -> Ricordi e pietre miliari
                      - data/growth_records.json -> Storico misure di crescita
                      - data/photos_index.json  -> Indice delle foto
                      - photos/                 -> Foto originali di album e ricordi (se incluse)

                    I riferimenti alle immagini dimostrative integrate nell’app sono conservati nei ricordi o nell’indice.
                    Se non esiste un file locale, i relativi nomi compaiono in bundledPhotoKeysWithoutFile:
                    non sono fotografie personali e non sono creati file sostitutivi.
                    Il controllo dello ZIP nell’app è disponibile entro i limiti di dimensione e numero di file.
                    Il ripristino non è ancora disponibile.
                    Generato con amore da GenitoriAI ✨
                """.trimIndent()
                addTextToZip(zos, "LEGGIMI.txt", readme)
            }
            coroutine.ensureActive()
            // Local cache file only; a closed ZIP becomes visible in the completed list.
            if (zipFile.exists() || !staging.renameTo(zipFile)) {
                throw IOException("Impossibile completare il backup.")
            }
            return zipFile
        } finally {
            staging.delete()
        }
    }

    fun shareBackup(context: Context, zipFile: File) {
        if (!zipFile.exists()) return
        val authority = "${context.packageName}.fileprovider"
        val uri: Uri = FileProvider.getUriForFile(context, authority, zipFile)

        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Backup GenitoriAI 📦")
            putExtra(Intent.EXTRA_TEXT, "Ecco il backup completo dei dati di GenitoriAI!")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Condividi Backup"))
    }

    internal fun inspectLegacyBackup(
        context: Context,
        zipUri: Uri,
        checkActive: () -> Unit
    ): LegacyBackupSummary =
        context.contentResolver.openInputStream(zipUri)?.use { input ->
            LegacyBackupInspector.inspect(input, context.cacheDir, checkActive)
        } ?: throw BackupPreviewException(BackupPreviewProblem.UNREADABLE)

    /**
     * Legacy ZIP restore used to erase records as entries were read and allowed
     * untrusted paths in photos/. It is disabled until inspect/stage/snapshot
     * and rollback-safe restore are available. Export remains available.
     */
    @Suppress("UNUSED_PARAMETER")
    suspend fun restoreFromBackup(context: Context, babyDao: BabyDao, zipUri: Uri): Int {
        throw IllegalStateException(
            "Ripristino temporaneamente non disponibile: la verifica preventiva " +
            "degli archivi e il ripristino senza perdita dati sono in preparazione."
        )
    }

    fun listExistingBackups(context: Context): List<File> {
        val backupDir = File(context.cacheDir, "genitoriai_backups")
        if (!backupDir.exists()) return emptyList()
        return backupDir.listFiles()?.filter { it.isFile && it.name.endsWith(".zip") }
            ?.sortedByDescending { it.lastModified() } ?: emptyList()
    }

    fun deleteBackup(file: File) {
        if (file.exists()) file.delete()
    }

    data class BackupCleanupResult(
        val deletedCount: Int = 0,
        val unconfirmedCount: Int = 0,
        val inventoryConfirmed: Boolean = true,
    )

    fun cleanupOldBackups(context: Context, olderThanDays: Int = 30): BackupCleanupResult {
        val cutoff = System.currentTimeMillis() - (olderThanDays.toLong() * 24 * 60 * 60 * 1000)
        val cacheRoot = try {
            context.cacheDir.canonicalFile
        } catch (_: IOException) {
            return BackupCleanupResult(inventoryConfirmed = false)
        } catch (_: SecurityException) {
            return BackupCleanupResult(inventoryConfirmed = false)
        }
        return cleanupOldBackupsInDirectory(File(cacheRoot, "genitoriai_backups"), cutoff)
    }

    internal fun cleanupOldBackupsInDirectory(
        backupDir: File,
        cutoff: Long,
        delete: (File) -> Boolean = { it.delete() },
    ): BackupCleanupResult {
        val entries = try {
            if (backupDir.canonicalFile != backupDir.absoluteFile) {
                return BackupCleanupResult(inventoryConfirmed = false)
            }
            if (!backupDir.isDirectory) {
                // A failed exists()/list() is not proof that no backups remain.
                val parentNames = backupDir.parentFile?.list()
                return BackupCleanupResult(
                    inventoryConfirmed = parentNames != null && backupDir.name !in parentNames,
                )
            }
            backupDir.listFiles() ?: return BackupCleanupResult(inventoryConfirmed = false)
        } catch (_: IOException) {
            return BackupCleanupResult(inventoryConfirmed = false)
        } catch (_: SecurityException) {
            return BackupCleanupResult(inventoryConfirmed = false)
        }

        var deletedCount = 0
        var unconfirmedCount = 0
        entries.filter { it.name.endsWith(".zip") }.forEach { file ->
            try {
                if (file.canonicalFile != file.absoluteFile) {
                    unconfirmedCount++
                    return@forEach
                }
                if (file.isDirectory) return@forEach
                if (!file.isFile) {
                    unconfirmedCount++
                    return@forEach
                }
                val modified = file.lastModified()
                if (modified == 0L) {
                    unconfirmedCount++
                } else if (modified < cutoff) {
                    if (delete(file)) deletedCount++ else unconfirmedCount++
                }
            } catch (_: IOException) {
                unconfirmedCount++
            } catch (_: SecurityException) {
                unconfirmedCount++
            }
        }
        return BackupCleanupResult(deletedCount, unconfirmedCount)
    }

    // Helper methods for writing ZIP entries
    private fun addTextToZip(zos: ZipOutputStream, entryPath: String, text: String) {
        zos.putNextEntry(ZipEntry(entryPath))
        zos.write(text.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun addFileToZip(
        zos: ZipOutputStream,
        entryPath: String,
        file: File,
        checkActive: () -> Unit,
    ) {
        val expectedBytes = file.length()
        var copiedBytes = 0L
        zos.putNextEntry(ZipEntry(entryPath))
        FileInputStream(file).use { fis ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                checkActive()
                val count = fis.read(buffer)
                if (count == -1) break
                if (count == 0) throw IOException("Lettura foto incompleta.")
                copiedBytes += count
                if (copiedBytes > expectedBytes) throw IOException("Foto modificata durante il backup.")
                zos.write(buffer, 0, count)
            }
        }
        if (copiedBytes == 0L || copiedBytes != expectedBytes || file.length() != expectedBytes) {
            throw IOException("Foto modificata durante il backup.")
        }
        zos.closeEntry()
    }
}
