package com.example

import android.content.Context
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.data.LogEntry
import com.example.data.Milestone
import com.example.data.PhotoEntry
import com.example.service.BackupService
import com.example.service.BackupPreviewException
import com.example.service.BackupPreviewProblem
import com.example.service.LegacyBackupInspector
import kotlinx.coroutines.async
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.UUID
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupExportTest {
    @get:Rule val scratch = TemporaryFolder()

    @Test
    fun cleanupReportsPartialDeletionAndPreservesFreshAndUnrelatedFiles() {
        val directory = scratch.newFolder("cleanup").canonicalFile
        val cutoff = 2_000_000L
        fun file(name: String, modified: Long) = File(directory, name).apply {
            writeText("fixture")
            assertTrue(setLastModified(modified))
        }
        val removed = file("remove.zip", 1_000_000L)
        val retained = file("retained.zip", 1_000_000L)
        val denied = file("denied.zip", 1_000_000L)
        val fresh = file("fresh.zip", 3_000_000L)
        val unrelated = file("unrelated.part", 1_000_000L)
        val attempts = mutableSetOf<String>()
        val result = BackupService.cleanupOldBackupsInDirectory(directory, cutoff) {
            attempts.add(it.name)
            when (it.name) {
                retained.name -> false
                denied.name -> throw SecurityException("fixture denial")
                else -> it.delete()
            }
        }

        assertTrue(result.inventoryConfirmed)
        assertEquals(1, result.deletedCount)
        assertEquals(2, result.unconfirmedCount)
        assertEquals(setOf(removed.name, retained.name, denied.name), attempts)
        assertFalse(removed.exists())
        assertTrue(retained.exists())
        assertTrue(denied.exists())
        assertTrue(fresh.exists())
        assertTrue(unrelated.exists())

        val allFailed = BackupService.cleanupOldBackupsInDirectory(directory, cutoff) { false }
        assertEquals(0, allFailed.deletedCount)
        assertEquals(2, allFailed.unconfirmedCount)
        assertTrue(allFailed.inventoryConfirmed)
    }

    @Test
    fun cleanupDistinguishesConfirmedAbsenceFromAnInvalidDirectory() {
        val parent = scratch.newFolder("cleanup-parent").canonicalFile
        val absent = BackupService.cleanupOldBackupsInDirectory(File(parent, "missing"), 2_000_000L)
        assertTrue(absent.inventoryConfirmed)
        assertEquals(0, absent.deletedCount)
        assertEquals(0, absent.unconfirmedCount)

        val invalid = File(parent, "not-a-directory").apply { writeText("fixture") }
        val unknown = BackupService.cleanupOldBackupsInDirectory(invalid, 2_000_000L)
        assertFalse(unknown.inventoryConfirmed)
        assertTrue(invalid.exists())
    }

    @Test
    fun newExportPreservesFieldsMissingFromOldExporter() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            val profile = BabyProfile(name = "Fixture", birthDateTimestamp = 1000L, feedingType = "MIXED", isMale = false)
            val feed = LogEntry(id = 1, type = "FEED", timestamp = 2000L, feedType = "BREAST", durationMins = 15)
            val solid = LogEntry(id = 2, type = "SOLID", timestamp = 3000L, pappaType = "PIECES")
            val active = LogEntry(id = 3, type = "SLEEP", timestamp = 4000L, isSleepActive = true)
            val ended = LogEntry(id = 4, type = "SLEEP", timestamp = 5000L, sleepEndTime = 65000L, durationMins = 1)
            dao.insertBabyProfile(profile)
            listOf(feed, solid, active, ended).forEach { dao.insertLog(it) }
            val file = BackupService.createBackup(context, dao, "Stale profile text", false)
            try {
                ZipFile(file).use { zip ->
                    fun text(name: String) = zip.getInputStream(zip.getEntry(name)).bufferedReader().use { it.readText() }
                    val exportedProfile = JSONObject(text("data/profile.json"))
                    assertFalse(exportedProfile.getBoolean("isMale"))
                    assertEquals(profile.name, JSONObject(text("manifest.json")).getString("babyName"))
                    val logs = JSONArray(text("data/logs.json"))
                    val byId = (0 until logs.length()).associate { i -> logs.getJSONObject(i).let { it.getLong("id") to it } }
                    assertEquals("BREAST", byId.getValue(1L).getString("feedType"))
                    assertEquals("PIECES", byId.getValue(2L).getString("pappaType"))
                    assertTrue(byId.getValue(3L).getBoolean("isSleepActive"))
                    assertTrue(byId.getValue(3L).has("sleepEndTime"))
                    assertTrue(byId.getValue(3L).isNull("sleepEndTime"))
                    assertEquals(65000L, byId.getValue(4L).getLong("sleepEndTime"))
                    assertFalse(byId.getValue(4L).getBoolean("isSleepActive"))
                    assertTrue(text("LEGGIMI.txt").contains("ripristino non è ancora disponibile"))
                }
                assertEquals(4, file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }.logs)
                assertEquals(profile, dao.getBabyProfile())
                assertEquals(listOf(ended, active, solid, feed), dao.getAllLogs())
            } finally {
                file.delete()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun snapshotNeverMixesProfilesAndLogsAcrossAtomicWriterUpdates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            suspend fun write(version: Int) = db.withTransaction {
                dao.insertBabyProfile(BabyProfile(name = "Fixture-$version", birthDateTimestamp = 1000L, feedingType = "MIXED"))
                dao.clearAllLogs()
                dao.insertLog(LogEntry(id = 1, type = "FEED", timestamp = version.toLong(), feedType = "BOTTLE"))
            }
            write(1)
            val start = CompletableDeferred<Unit>()
            val writer = async(Dispatchers.IO) {
                start.await()
                (2..25).forEach { write(it) }
            }
            val reader = async(Dispatchers.IO) {
                start.await()
                repeat(25) {
                    val snapshot = dao.readBackupSnapshot()
                    assertEquals("Fixture-${snapshot.logs.single().timestamp}", snapshot.profile!!.name)
                }
            }
            start.complete(Unit)
            writer.await()
            reader.await()
            assertEquals("Fixture-25", dao.readBackupSnapshot().profile!!.name)
        } finally {
            db.close()
        }
    }

    @Test
    fun concurrentExportsUseDistinctSafePathsAndPreserveBothArchives() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            val hostileName = "../../../fixture-child"
            dao.insertBabyProfile(BabyProfile(name = hostileName, birthDateTimestamp = 1000L, feedingType = "MIXED"))
            val files = listOf(
                async(Dispatchers.IO) { BackupService.createBackup(context, dao, hostileName, false) },
                async(Dispatchers.IO) { BackupService.createBackup(context, dao, hostileName, false) },
            ).awaitAll()
            try {
                assertNotEquals(files[0], files[1])
                files.forEach { file ->
                    assertEquals(File(context.cacheDir, "genitoriai_backups").canonicalFile, file.canonicalFile.parentFile)
                    assertFalse(file.name.contains("fixture-child"))
                    assertTrue(file.name.endsWith(".zip"))
                    ZipFile(file).use { assertNotNull(it.getEntry("manifest.json")) }
                }
            } finally {
                files.forEach { it.delete() }
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun fullExportDeduplicatesFileReferencesAndRetainsIndex() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        val key = "fixture-${UUID.randomUUID()}"
        val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
        val photo = File(photoDir, "$key.jpg")
        val bytes = byteArrayOf(1, 2, 3, 4)
        photo.writeBytes(bytes)
        try {
            val dao = db.babyDao()
            dao.insertPhotoEntry(PhotoEntry(id = 1L, localPath = key, timestamp = 1000L, tag = "FAMIGLIA"))
            dao.insertPhotoEntry(PhotoEntry(id = 2L, localPath = key, timestamp = 2000L, tag = "QUOTIDIANO"))
            val file = BackupService.createBackup(context, dao, "Fixture", true)
            try {
                val inventory = file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                assertEquals(2, inventory.photosIndexed)
                assertEquals(1, inventory.photoFilesPresent)
                ZipFile(file).use { zip ->
                    assertArrayEquals(bytes, zip.getInputStream(zip.getEntry("photos/$key.jpg")).use { it.readBytes() })
                }
                assertEquals(2, dao.getAllPhotoEntries().size)
            } finally {
                file.delete()
            }
        } finally {
            photo.delete()
            db.close()
        }
    }

    @Test
    fun fullExportRetainsAllThreeBundledReferencesWithoutFabricatingFiles() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        val keys = listOf("baby_smiling", "baby_sleeping", "baby_playing")
        // A fresh test app context has the built-in drawables but no local JPEGs.
        assertTrue(keys.none { File(context.filesDir, "photos/$it.jpg").exists() })
        try {
            val dao = db.babyDao()
            keys.forEachIndexed { index, key ->
                dao.insertPhotoEntry(PhotoEntry(id = index + 1L, localPath = key, timestamp = index.toLong(), tag = "FAMIGLIA"))
            }
            val file = BackupService.createBackup(context, dao, "Fixture", true)
            try {
                ZipFile(file).use { zip ->
                    val manifest = JSONObject(zip.getInputStream(zip.getEntry("manifest.json")).bufferedReader().use { it.readText() })
                    val bundled = manifest.getJSONArray("bundledPhotoKeysWithoutFile")
                    assertEquals(keys.toSet(), (0 until bundled.length()).map { bundled.getString(it) }.toSet())
                    keys.forEach { assertNull(zip.getEntry("photos/$it.jpg")) }
                    val index = JSONArray(zip.getInputStream(zip.getEntry("data/photos_index.json")).bufferedReader().use { it.readText() })
                    assertEquals(keys.toSet(), (0 until index.length()).map { index.getJSONObject(it).getString("localPath") }.toSet())
                }
                val inventory = file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                assertEquals(3, inventory.photosIndexed)
                assertEquals(0, inventory.photoFilesPresent)
                assertEquals(3, inventory.bundledWithoutFile)
                assertEquals(0, inventory.missingPhotoFiles)
                assertEquals(3, dao.getAllPhotoEntries().size)
            } finally {
                file.delete()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun fullExportPreservesAnExistingLocalFileForABundledKey() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        val key = "baby_sleeping"
        val local = File(File(context.filesDir, "photos").apply { mkdirs() }, "$key.jpg")
        assertFalse(local.exists())
        val fixture = byteArrayOf(5, 6, 7)
        local.writeBytes(fixture)
        try {
            val dao = db.babyDao()
            dao.insertPhotoEntry(PhotoEntry(id = 1, localPath = key, timestamp = 1000L, tag = "FAMIGLIA"))
            val file = BackupService.createBackup(context, dao, "Fixture", true)
            try {
                ZipFile(file).use { zip ->
                    assertArrayEquals(fixture, zip.getInputStream(zip.getEntry("photos/$key.jpg")).use { it.readBytes() })
                }
                val inventory = file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                assertEquals(1, inventory.photoFilesPresent)
                assertEquals(0, inventory.bundledWithoutFile)
                assertEquals(0, inventory.missingPhotoFiles)
            } finally {
                file.delete()
            }
        } finally {
            local.delete()
            db.close()
        }
    }

    @Test
    fun previewRejectsFalseOrUnindexedBundledDeclarations() {
        fun inspect(declared: String, key: String = "fixture-photo", withFile: Boolean = false, type: String = "full") {
            val entries = mutableMapOf(
                "manifest.json" to """{"app":"GenitoriAI","version":"1.0.0","type":"$type","totalLogs":0,"totalRoutines":0,"totalMilestones":0,"totalGrowthRecords":0,"totalPhotos":1,"bundledPhotoKeysWithoutFile":$declared}""",
                "data/logs.json" to "[]",
                "data/routines.json" to "[]",
                "data/milestones.json" to "[]",
                "data/growth_records.json" to "[]",
                "data/photos_index.json" to """[{"id":1,"localPath":"$key"}]""",
            )
            if (withFile) entries["photos/$key.jpg"] = "fixture"
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use { zip ->
                entries.forEach { (name, value) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(value.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            try {
                LegacyBackupInspector.inspect(bytes.toByteArray().inputStream(), scratch.root)
                fail("Invalid bundled declaration must not hide a missing user photo")
            } catch (e: BackupPreviewException) {
                assertEquals(BackupPreviewProblem.DAMAGED, e.problem)
            }
        }
        inspect("""["fixture-photo"]""")
        inspect("""["baby_smiling"]""")
        inspect("""null""")
        inspect("""["baby_smiling","baby_smiling"]""", key = "baby_smiling")
        inspect("""["baby_smiling"]""", key = "baby_smiling", withFile = true)
        inspect("""["baby_smiling"]""", key = "baby_smiling", type = "light")
    }

    @Test
    fun fullExportIncludesMilestoneOnlyAndSharedFilesWithoutInventingAlbumRows() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        val milestoneOnly = "fixture-${UUID.randomUUID()}"
        val shared = "fixture-${UUID.randomUUID()}"
        val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
        val onlyFile = File(photoDir, "$milestoneOnly.jpg")
        val sharedFile = File(photoDir, "$shared.jpg")
        val onlyBytes = byteArrayOf(1, 3, 5)
        val sharedBytes = byteArrayOf(2, 4, 6)
        onlyFile.writeBytes(onlyBytes)
        sharedFile.writeBytes(sharedBytes)
        assertFalse(File(photoDir, "baby_sleeping.jpg").exists())
        try {
            val dao = db.babyDao()
            dao.insertPhotoEntry(PhotoEntry(id = 1L, localPath = milestoneOnly, timestamp = 1000L, tag = "FAMIGLIA"))
            dao.insertPhotoEntry(PhotoEntry(id = 2L, localPath = shared, timestamp = 2000L, tag = "QUOTIDIANO"))
            dao.insertPhotoEntry(PhotoEntry(id = 3L, localPath = shared, timestamp = 3000L, tag = "FAMIGLIA"))
            dao.insertMilestone(Milestone(id = 1L, title = "Fixture", description = null,
                timestamp = 4000L, category = "MOTORIO", photoPaths = milestoneOnly))
            dao.insertMilestone(Milestone(id = 2L, title = "Fixture 2", description = null,
                timestamp = 5000L, category = "MOTORIO", photoPaths = "$shared, baby_sleeping"))
            // Mirrors the source-supported state after removing the album row:
            // a milestone still refers to these retained originals.
            dao.deletePhotoEntryById(1L)
            assertTrue(onlyFile.isFile)
            val file = BackupService.createBackup(context, dao, "Fixture", true)
            try {
                ZipFile(file).use { zip ->
                    fun text(name: String) = zip.getInputStream(zip.getEntry(name)).bufferedReader().use { it.readText() }
                    assertNotNull(zip.getEntry("photos/$milestoneOnly.jpg"))
                    assertArrayEquals(onlyBytes, zip.getInputStream(zip.getEntry("photos/$milestoneOnly.jpg")).use { it.readBytes() })
                    assertArrayEquals(sharedBytes, zip.getInputStream(zip.getEntry("photos/$shared.jpg")).use { it.readBytes() })
                    assertEquals(setOf("photos/$milestoneOnly.jpg", "photos/$shared.jpg"),
                        zip.entries().asSequence().map { it.name }.filter { it.startsWith("photos/") }.toSet())
                    val manifest = JSONObject(text("manifest.json"))
                    assertEquals(2, manifest.getInt("totalPhotos"))
                    assertEquals("baby_sleeping", manifest.getJSONArray("bundledPhotoKeysWithoutFile").getString(0))
                    val milestones = JSONArray(text("data/milestones.json"))
                    val paths = (0 until milestones.length()).map { milestones.getJSONObject(it).getString("photoPaths") }.toSet()
                    assertEquals(setOf(milestoneOnly, "$shared, baby_sleeping"), paths)
                }
                val inventory = file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                assertEquals(2, inventory.photosIndexed)
                assertEquals(2, inventory.photoFilesPresent)
                assertEquals(1, inventory.bundledWithoutFile)
                assertEquals(0, inventory.missingPhotoFiles)
                assertEquals(2, dao.getAllPhotoEntries().size)
                assertEquals(2, dao.getAllMilestones().size)
            } finally {
                file.delete()
            }
        } finally {
            onlyFile.delete()
            sharedFile.delete()
            db.close()
        }
    }

    @Test
    fun missingMilestoneOnlyOriginalRejectsFullWithoutAffectingLightExport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            val missing = "missing-${UUID.randomUUID()}"
            dao.insertMilestone(Milestone(id = 1L, title = "Fixture", description = null,
                timestamp = 1000L, category = "MOTORIO", photoPaths = missing))
            val light = BackupService.createBackup(context, dao, "Fixture", false)
            try {
                val summary = light.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                assertFalse(summary.full)
                assertEquals(1, summary.milestones)
                assertEquals(0, summary.photoFilesPresent)
                val before = light.parentFile!!.list()!!.toSet()
                val original = light.readBytes()
                try {
                    BackupService.createBackup(context, dao, "Fixture", true)
                    fail("Missing milestone-only original must not produce a full backup")
                } catch (_: IOException) {
                    assertEquals(before, light.parentFile!!.list()!!.toSet())
                    assertArrayEquals(original, light.readBytes())
                    assertEquals(missing, dao.getAllMilestones().single().photoPaths)
                }
            } finally {
                light.delete()
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun fullExportRejectsMilestoneReferenceToSiblingSymlink() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        val photoDir = File(context.filesDir, "photos").apply { mkdirs() }
        val unrelatedFile = File(photoDir, "fixture-${UUID.randomUUID()}.jpg")
        val key = "fixture-${UUID.randomUUID()}"
        val link = File(photoDir, "$key.jpg")
        val bytes = byteArrayOf(7, 8, 9)
        unrelatedFile.writeBytes(bytes)
        try {
            java.nio.file.Files.createSymbolicLink(link.toPath(), unrelatedFile.toPath())
            val dao = db.babyDao()
            dao.insertMilestone(Milestone(id = 1L, title = "Fixture", description = null,
                timestamp = 1000L, category = "MOTORIO", photoPaths = key))
            val light = BackupService.createBackup(context, dao, "Fixture", false)
            try {
                val before = light.parentFile!!.list()!!.toSet()
                val original = light.readBytes()
                try {
                    BackupService.createBackup(context, dao, "Fixture", true)
                    fail("A link must not substitute a different private photo")
                } catch (_: IOException) {
                    assertEquals(before, light.parentFile!!.list()!!.toSet())
                    assertArrayEquals(original, light.readBytes())
                    assertArrayEquals(bytes, unrelatedFile.readBytes())
                    assertTrue(java.nio.file.Files.isSymbolicLink(link.toPath()))
                }
            } finally {
                light.delete()
            }
        } finally {
            link.delete()
            unrelatedFile.delete()
            db.close()
        }
    }

    @Test
    fun legacyFullPreviewReportsMissingMilestoneFilesAndRejectsUnreferencedFiles() {
        val entries = mapOf(
            "manifest.json" to """{"app":"GenitoriAI","version":"1.0.0","type":"full","totalLogs":0,"totalRoutines":0,"totalMilestones":1,"totalGrowthRecords":0,"totalPhotos":0}""",
            "data/logs.json" to "[]",
            "data/routines.json" to "[]",
            "data/milestones.json" to """[{"id":1,"photoPaths":"photo-1"}]""",
            "data/growth_records.json" to "[]",
            "data/photos_index.json" to "[]",
        )
        fun inspect(files: Map<String, String>): com.example.service.LegacyBackupSummary {
            val bytes = ByteArrayOutputStream()
            ZipOutputStream(bytes).use { zip ->
                files.forEach { (name, value) ->
                    zip.putNextEntry(ZipEntry(name))
                    zip.write(value.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()
                }
            }
            return LegacyBackupInspector.inspect(bytes.toByteArray().inputStream(), scratch.root)
        }
        assertEquals(1, inspect(entries).missingPhotoFiles)
        // Historical text-only exports need not resolve obsolete photo paths.
        val lightWithLegacyPath = entries + (
            "manifest.json" to entries.getValue("manifest.json").replace("\"type\":\"full\"", "\"type\":\"light\"")
        ) + ("data/milestones.json" to """[{"id":1,"photoPaths":"../outside"}]""")
        val lightSummary = inspect(lightWithLegacyPath)
        assertFalse(lightSummary.full)
        assertEquals(1, lightSummary.milestones)
        assertEquals(0, lightSummary.missingPhotoFiles)
        val present = inspect(entries + ("photos/photo-1.jpg" to "fixture"))
        assertEquals(1, present.photoFilesPresent)
        assertEquals(0, present.missingPhotoFiles)
        for (invalid in listOf(
                entries + ("photos/not-referenced.jpg" to "fixture"),
                entries + ("data/milestones.json" to """[{"id":1,"photoPaths":"../outside"}]""")
        )) {
            try {
                inspect(invalid)
                fail("Unsafe or unrelated photo reference must not be accepted")
            } catch (e: BackupPreviewException) {
                assertEquals(BackupPreviewProblem.DAMAGED, e.problem)
            }
        }
        assertTrue(scratch.root.listFiles()!!.isEmpty())
    }

    @Test
    fun missingPhotoDoesNotLeavePartialArchiveOrOverwriteExistingExport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            dao.insertPhotoEntry(PhotoEntry(id = 1L, localPath = "missing-${UUID.randomUUID()}", timestamp = 1000L, tag = "FAMIGLIA"))
            val light = BackupService.createBackup(context, dao, "Fixture", false)
            try {
                val original = light.readBytes()
                val before = light.parentFile!!.list()!!.toSet()
                try {
                    BackupService.createBackup(context, dao, "Fixture", true)
                    fail("Missing full-backup photo must fail explicitly")
                } catch (_: IOException) {
                    assertEquals(before, light.parentFile!!.list()!!.toSet())
                    assertArrayEquals(original, light.readBytes())
                    assertEquals(1, dao.getAllPhotoEntries().size)
                }
            } finally {
                light.delete()
            }
        } finally {
            db.close()
        }
    }
}
