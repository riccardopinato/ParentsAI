package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.BabyDatabase
import com.example.data.BabyProfile
import com.example.data.LogEntry
import com.example.service.BackupPreviewException
import com.example.service.BackupPreviewProblem
import com.example.service.BackupService
import com.example.service.LegacyBackupInspector
import com.example.service.LegacyBackupSummary
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupPreviewTest {
    @get:Rule val scratch = TemporaryFolder()

    @Test
    fun fullExportInventoryCountsActualPhotoFilesAndRecords() {
        val backup = zip(validEntries("full") + mapOf(
            "data/photos_index.json" to """[{"id":1,"localPath":"photo-1"}]""",
            "photos/photo-1.jpg" to "fixture"
        ))
        assertEquals(
            LegacyBackupSummary(true, true, 1, 0, 0, 0, 1, 1),
            inspect(backup)
        )
        assertTrue(scratch.root.listFiles()!!.isEmpty())
    }

    @Test
    fun legacyLightExportSeparatesPhotoMetadataFromFiles() {
        val backup = zip(validEntries("light") + (
            "data/photos_index.json" to """[{"id":1,"localPath":"photo-1"}]"""
        ))
        assertEquals(
            LegacyBackupSummary(false, true, 1, 0, 0, 0, 1, 0),
            inspect(backup)
        )
    }

    @Test
    fun missingPhotoIsNotReportedAsPresentInFullExport() {
        val backup = zip(validEntries("full") + (
            "data/photos_index.json" to """[{"id":1,"localPath":"photo-1"}]"""
        ))
        assertEquals(0, inspect(backup).photoFilesPresent)
    }

    @Test
    fun rejectsMismatchedCountsAndIncompleteArchives() {
        assertProblem(BackupPreviewProblem.DAMAGED, zip(validEntries("full") + ("data/logs.json" to "[]")))
        assertProblem(BackupPreviewProblem.DAMAGED, zip(validEntries("full") - "data/routines.json"))
        val complete = zip(validEntries("full"))
        assertProblem(BackupPreviewProblem.DAMAGED, complete.copyOf(complete.size - 22))
        assertTrue(scratch.root.listFiles()!!.isEmpty())
    }

    @Test
    fun unknownFormatAndUnexpectedFileAreNotPresentedAsValid() {
        assertProblem(BackupPreviewProblem.UNRECOGNIZED, zip(mapOf("other.txt" to "not a backup")))
        assertProblem(BackupPreviewProblem.DAMAGED, zip(validEntries("full") + ("other.txt" to "extra")))
    }

    @Test
    fun oversizeEntryIsRejectedAndCancellationClearsScratch() {
        val backup = zip(validEntries("light") + ("LEGGIMI.txt" to "a".repeat(4 * 1024 * 1024 + 1)))
        assertProblem(BackupPreviewProblem.TOO_LARGE, backup)
        try {
            LegacyBackupInspector.inspect(backup.inputStream(), scratch.root) { throw CancellationException() }
            fail("Cancellation must propagate")
        } catch (_: CancellationException) {
            assertTrue(scratch.root.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun actualLegacyExporterStaysReadableAndNoDiaryRowsAreChanged() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = Room.inMemoryDatabaseBuilder(context, BabyDatabase::class.java).build()
        try {
            val dao = db.babyDao()
            val profile = BabyProfile(name = "Fixture", birthDateTimestamp = 1_000L, feedingType = "MIXED")
            val entry = LogEntry(id = 7L, type = "SLEEP", timestamp = 60_000L, isSleepActive = true)
            dao.insertBabyProfile(profile)
            dao.insertLog(entry)
            val file = BackupService.createBackup(context, dao, "Synthetic", includePhotos = false)
            try {
                assertEquals(
                    LegacyBackupSummary(false, true, 1, 0, 0, 0, 0, 0),
                    file.inputStream().use { LegacyBackupInspector.inspect(it, scratch.root) }
                )
                assertProblem(BackupPreviewProblem.DAMAGED, zip(validEntries("light") - "data/routines.json"))
                assertEquals(profile, dao.getBabyProfile())
                assertEquals(listOf(entry), dao.getAllLogs())
                assertTrue(scratch.root.listFiles()!!.isEmpty())
            } finally {
                file.delete()
            }
        } finally {
            db.close()
        }
    }

    private fun inspect(bytes: ByteArray) =
        LegacyBackupInspector.inspect(bytes.inputStream(), scratch.root)

    private fun assertProblem(expected: BackupPreviewProblem, bytes: ByteArray) {
        try {
            inspect(bytes)
            fail("Expected " + expected)
        } catch (e: BackupPreviewException) {
            assertEquals(expected, e.problem)
        }
    }

    private fun validEntries(type: String) = mapOf(
        "manifest.json" to """
            {"app":"GenitoriAI","version":"1.0.0","type":"$type","totalLogs":1,
             "totalRoutines":0,"totalMilestones":0,"totalGrowthRecords":0,"totalPhotos":1}
        """.trimIndent(),
        "data/profile.json" to """{"id":1}""",
        "data/logs.json" to """[{"id":7}]""",
        "data/routines.json" to "[]",
        "data/milestones.json" to "[]",
        "data/growth_records.json" to "[]",
        "data/photos_index.json" to """[{"id":1,"localPath":"photo-1"}]"""
    )

    private fun zip(entries: Map<String, String>): ByteArray {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { output ->
            entries.forEach { (name, value) ->
                output.putNextEntry(ZipEntry(name))
                output.write(value.toByteArray(Charsets.UTF_8))
                output.closeEntry()
            }
        }
        return bytes.toByteArray()
    }
}
