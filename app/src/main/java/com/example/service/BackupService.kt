package com.example.service

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import androidx.core.content.FileProvider
import com.example.data.BabyDao
import com.example.data.BabyProfile
import com.example.data.LogEntry
import com.example.data.Milestone
import com.example.data.GrowthRecord
import com.example.data.PhotoEntry
import com.example.data.RoutineItem
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupService {

    private val dateFormat = SimpleDateFormat("yyyy-MM-dd_HHmmss", Locale.getDefault())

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
        val timestamp = dateFormat.format(now)
        val backupPrefix = if (includePhotos) "GenitoriAI_Backup" else "GenitoriAI_Light"
        val zipFileName = "${backupPrefix}_${babyName}_$timestamp.zip"

        val backupDir = File(context.cacheDir, "genitoriai_backups")
        if (!backupDir.exists()) backupDir.mkdirs()

        val zipFile = File(backupDir, zipFileName)
        ZipOutputStream(FileOutputStream(zipFile)).use { zos ->
            // 1. Fetch data
            val profile = babyDao.getBabyProfile()
            val logs = babyDao.getAllLogs()
            val routines = babyDao.getAllRoutineItems()
            val milestones = babyDao.getAllMilestones()
            val growthRecords = babyDao.getAllGrowthRecords()
            val photos = babyDao.getAllPhotoEntries()

            // 2. manifest.json
            val manifest = JSONObject().apply {
                put("app", "GenitoriAI")
                put("babyName", babyName)
                put("exportDate", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.getDefault()).format(now))
                put("type", if (includePhotos) "full" else "light")
                put("version", "1.0.0")
                put("totalLogs", logs.size)
                put("totalRoutines", routines.size)
                put("totalMilestones", milestones.size)
                put("totalGrowthRecords", growthRecords.size)
                put("totalPhotos", photos.size)
            }
            addTextToZip(zos, "manifest.json", manifest.toString(2))

            // 3. profile.json
            if (profile != null) {
                val profileObj = JSONObject().apply {
                    put("id", profile.id)
                    put("name", profile.name)
                    put("birthDateTimestamp", profile.birthDateTimestamp)
                    put("feedingType", profile.feedingType)
                }
                addTextToZip(zos, "data/profile.json", profileObj.toString(2))
            }

            // 4. logs.json
            val logsArr = JSONArray()
            logs.forEach { log ->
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
                }
                logsArr.put(obj)
            }
            addTextToZip(zos, "data/logs.json", logsArr.toString(2))

            // 5. routines.json
            val routinesArr = JSONArray()
            routines.forEach { r ->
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

            // 9. Raw Photos
            if (includePhotos) {
                val photosDir = File(context.filesDir, "photos")
                if (photosDir.exists()) {
                    photos.forEach { p ->
                        val localPath = p.localPath
                        val photoFile = File(photosDir, "$localPath.jpg")
                        if (photoFile.exists()) {
                            addFileToZip(zos, "photos/$localPath.jpg", photoFile)
                        }
                    }
                }
            }

            // 10. LEGGIMI.txt
            val readme = """
                ===========================================
                🍼  GenitoriAI — Backup Android
                ===========================================

                Nome bambino: $babyName
                Data esportazione: ${SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.ITALIAN).format(now)}

                Contenuto dell'archivio:
                  - manifest.json           -> Metadati del backup
                  - data/profile.json       -> Profilo bambino
                  - data/logs.json          -> Registri attività pappe, nanne e cambi
                  - data/routines.json      -> Routine programmate
                  - data/milestones.json    -> Ricordi e pietre miliari
                  - data/growth_records.json -> Storico misure di crescita
                  - data/photos_index.json  -> Indice delle foto
                  - photos/                 -> Foto originali (se incluse)

                Per ripristinare questo backup, seleziona lo ZIP all'interno dell'app GenitoriAI.
                Generato con amore da GenitoriAI ✨
            """.trimIndent()
            addTextToZip(zos, "LEGGIMI.txt", readme)
        }

        return zipFile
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

    suspend fun restoreFromBackup(context: Context, babyDao: BabyDao, zipUri: Uri): Int {
        val contentResolver = context.contentResolver
        val inputStream = contentResolver.openInputStream(zipUri) ?: return 0
        var restoredCount = 0

        val photosDir = File(context.filesDir, "photos")
        if (!photosDir.exists()) photosDir.mkdirs()

        ZipInputStream(inputStream).use { zis ->
            var entry: ZipEntry? = zis.nextEntry
            while (entry != null) {
                val name = entry.name
                if (!entry.isDirectory) {
                    when {
                        name == "data/profile.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val obj = JSONObject(jsonStr)
                            val profile = BabyProfile(
                                id = obj.optInt("id", 1),
                                name = obj.getString("name"),
                                birthDateTimestamp = obj.getLong("birthDateTimestamp"),
                                feedingType = obj.getString("feedingType")
                            )
                            babyDao.insertBabyProfile(profile)
                            restoredCount++
                        }
                        name == "data/logs.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val arr = JSONArray(jsonStr)
                            // Clear existing logs to avoid duplication if it is a complete restore
                            babyDao.clearAllLogs()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val log = LogEntry(
                                    id = obj.optLong("id", 0),
                                    type = obj.getString("type"),
                                    timestamp = obj.getLong("timestamp"),
                                    quantityMl = obj.optInt("quantityMl", 0),
                                    durationMins = obj.optInt("durationMins", 0),
                                    diaperStatus = obj.optString("diaperStatus", ""),
                                    diaperColor = obj.optString("diaperColor", ""),
                                    diaperNotes = obj.optString("diaperNotes", ""),
                                    aiAnalysisText = obj.optString("aiAnalysisText", ""),
                                    aiConfidence = obj.optString("aiConfidence", ""),
                                    isAiAnalyzed = obj.optBoolean("isAiAnalyzed", false)
                                )
                                babyDao.insertLog(log)
                                restoredCount++
                            }
                        }
                        name == "data/routines.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val arr = JSONArray(jsonStr)
                            babyDao.clearRoutine()
                            val list = mutableListOf<RoutineItem>()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                list.add(
                                    RoutineItem(
                                        id = obj.optLong("id", 0),
                                        time = obj.getString("time"),
                                        label = obj.getString("label"),
                                        type = obj.getString("type")
                                    )
                                )
                            }
                            babyDao.insertRoutineItems(list)
                            restoredCount += list.size
                        }
                        name == "data/milestones.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val arr = JSONArray(jsonStr)
                            babyDao.clearAllMilestones()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val milestone = Milestone(
                                    id = obj.optLong("id", 0),
                                    title = obj.getString("title"),
                                    description = if (obj.isNull("description")) null else obj.getString("description"),
                                    timestamp = obj.getLong("timestamp"),
                                    category = obj.getString("category"),
                                    photoPaths = obj.optString("photoPaths", ""),
                                    weightKg = if (obj.isNull("weightKg")) null else obj.optDouble("weightKg"),
                                    heightCm = if (obj.isNull("heightCm")) null else obj.optDouble("heightCm"),
                                    isAiSuggested = obj.optBoolean("isAiSuggested", false)
                                )
                                babyDao.insertMilestone(milestone)
                                restoredCount++
                            }
                        }
                        name == "data/growth_records.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val arr = JSONArray(jsonStr)
                            babyDao.clearAllGrowthRecords()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val record = GrowthRecord(
                                    id = obj.optLong("id", 0),
                                    timestamp = obj.getLong("timestamp"),
                                    weightKg = obj.getDouble("weightKg"),
                                    heightCm = obj.getDouble("heightCm"),
                                    headCircumferenceCm = obj.getDouble("headCircumferenceCm"),
                                    note = if (obj.isNull("note")) null else obj.getString("note")
                                )
                                babyDao.insertGrowthRecord(record)
                                restoredCount++
                            }
                        }
                        name == "data/photos_index.json" -> {
                            val jsonStr = zis.readAllBytes().decodeToString()
                            val arr = JSONArray(jsonStr)
                            babyDao.clearAllPhotoEntries()
                            for (i in 0 until arr.length()) {
                                val obj = arr.getJSONObject(i)
                                val entryPhoto = PhotoEntry(
                                    id = obj.optLong("id", 0),
                                    localPath = obj.getString("localPath"),
                                    timestamp = obj.getLong("timestamp"),
                                    caption = if (obj.isNull("caption")) null else obj.getString("caption"),
                                    milestoneId = if (obj.isNull("milestoneId")) null else obj.getLong("milestoneId"),
                                    tag = obj.getString("tag")
                                )
                                babyDao.insertPhotoEntry(entryPhoto)
                                restoredCount++
                            }
                        }
                        name.startsWith("photos/") && name.endsWith(".jpg") -> {
                            val fileName = name.substringAfter("photos/")
                            val photoFile = File(photosDir, fileName)
                            // Create parent if needed
                            photoFile.parentFile?.let { if (!it.exists()) it.mkdirs() }
                            FileOutputStream(photoFile).use { fos ->
                                zis.copyTo(fos)
                            }
                            restoredCount++
                        }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }
        return restoredCount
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

    fun cleanupOldBackups(context: Context, olderThanDays: Int = 30): Int {
        val backups = listExistingBackups(context)
        val cutoff = System.currentTimeMillis() - (olderThanDays.toLong() * 24 * 60 * 60 * 1000)
        var deletedCount = 0
        backups.forEach { file ->
            if (file.lastModified() < cutoff) {
                if (file.delete()) deletedCount++
            }
        }
        return deletedCount
    }

    // Helper methods for writing ZIP entries
    private fun addTextToZip(zos: ZipOutputStream, entryPath: String, text: String) {
        zos.putNextEntry(ZipEntry(entryPath))
        zos.write(text.toByteArray(Charsets.UTF_8))
        zos.closeEntry()
    }

    private fun addFileToZip(zos: ZipOutputStream, entryPath: String, file: File) {
        zos.putNextEntry(ZipEntry(entryPath))
        FileInputStream(file).use { fis ->
            fis.copyTo(zos)
        }
        zos.closeEntry()
    }

    private fun InputStream.readAllBytes(): ByteArray {
        return this.readBytes()
    }
}
