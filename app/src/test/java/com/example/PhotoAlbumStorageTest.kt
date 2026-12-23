package com.example

import com.example.service.PhotoAlbumStorage
import org.junit.Assert.*
import org.junit.Test
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import javax.imageio.ImageIO
import java.util.concurrent.CancellationException
import kotlinx.coroutines.runBlocking
import com.example.service.PhotoAlbumStorage.DeleteResult

class PhotoAlbumStorageTest {
    private fun jpeg(): ByteArray = ByteArrayOutputStream().use { output ->
        assertTrue(ImageIO.write(BufferedImage(5, 5, BufferedImage.TYPE_INT_RGB), "jpg", output))
        output.toByteArray()
    }
    private fun withDir(block: (File) -> Unit) {
        val dir = Files.createTempDirectory("photo-album-test").toFile()
        try { block(dir) } finally { dir.deleteRecursively() }
    }
    private fun import(dir: File, bytes: ByteArray, check: () -> Unit = {}) =
        PhotoAlbumStorage.importJpeg(dir, ByteArrayInputStream(bytes), check) { ImageIO.read(it) != null }

    @Test
    fun realJpegIsStoredExactlyAndSeparateImportsNeverOverwrite() = withDir { dir ->
        val bytes = jpeg()
        val first = import(dir, bytes)
        val second = import(dir, bytes)
        assertNotEquals(first, second)
        assertTrue(PhotoAlbumStorage.isImported(first))
        assertArrayEquals(bytes, PhotoAlbumStorage.existingPhoto(dir, first)!!.readBytes())
        assertArrayEquals(bytes, PhotoAlbumStorage.existingPhoto(dir, second)!!.readBytes())
        assertEquals(2, dir.listFiles()!!.size)
    }

    @Test
    fun missingInvalidAndHistoricalDemoKeysAreNeverRealPhotos() = withDir { dir ->
        File(dir, "baby_smiling.jpg").writeBytes(jpeg())
        File(dir, "empty.jpg").createNewFile()
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "baby_smiling"))
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "baby_sleeping"))
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "baby_playing"))
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "../escape"))
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "empty"))
        assertNull(PhotoAlbumStorage.existingPhoto(dir, "missing"))
        assertFalse(PhotoAlbumStorage.isImported("baby_smiling"))
        assertEquals(2, dir.listFiles()!!.size)
    }

    @Test
    fun malformedAndTruncatedJpegsLeaveNoPartialFiles() = withDir { dir ->
        for (invalid in listOf(byteArrayOf(), byteArrayOf(1,2,3), jpeg().dropLast(2).toByteArray())) {
            assertThrows(IOException::class.java) { import(dir, invalid) }
            assertTrue(dir.listFiles()!!.isEmpty())
        }
    }

    @Test
    fun imageValidationFailureLeavesNoPartialFiles() = withDir { dir ->
        assertThrows(IOException::class.java) {
            PhotoAlbumStorage.importJpeg(dir, ByteArrayInputStream(jpeg()), {}) { false }
        }
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun cancelledImportLeavesNoPartialFiles() = withDir { dir ->
        assertThrows(CancellationException::class.java) {
            import(dir, jpeg()) { throw CancellationException() }
        }
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun oversizedProviderIsRejectedWithoutMaterializingEntireInput() = withDir { dir ->
        val endless = object : InputStream() {
            override fun read(): Int = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int { b.fill(0, off, off + len); return len }
        }
        assertThrows(IOException::class.java) {
            PhotoAlbumStorage.importJpeg(dir, endless, {}) { error("must not validate oversized bytes") }
        }
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun providerReadFailureDoesNotDamageExistingImages() = withDir { dir ->
        val saved = import(dir, jpeg())
        val original = PhotoAlbumStorage.existingPhoto(dir,saved)!!.readBytes()
        val broken = object : InputStream() {
            override fun read(): Int = throw IOException("synthetic I/O failure")
        }
        assertThrows(IOException::class.java) {
            PhotoAlbumStorage.importJpeg(dir, broken, {}) { error("unreachable") }
        }
        assertEquals(1, dir.listFiles()!!.size)
        assertArrayEquals(original, PhotoAlbumStorage.existingPhoto(dir,saved)!!.readBytes())
    }
    @Test
    fun daoFailureLeavesExistingBytesAndDoesNotInspectOrUnlink() = withDir { dir ->
        val key = import(dir, jpeg())
        val original = PhotoAlbumStorage.existingPhoto(dir,key)!!.readBytes()
        val calls = mutableListOf<String>()
        val result = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, {
                calls += "delete"
                throw IOException("synthetic Room failure")
            }, {
                calls += "references"
                false
            }, {
                calls += "unlink"
                PhotoAlbumStorage.unlinkImported(dir,key)
            })
        }
        assertEquals(DeleteResult.INDEX_UNCONFIRMED, result)
        assertEquals(listOf("delete"), calls)
        assertArrayEquals(original, PhotoAlbumStorage.existingPhoto(dir,key)!!.readBytes())
    }

    @Test
    fun unconfirmedIndexDeletionAlsoPreservesBytes() = withDir { dir ->
        val key = import(dir, jpeg())
        val result = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, { false }, {
                error("must not query references")
            }, { error("must not unlink") })
        }
        assertEquals(DeleteResult.INDEX_UNCONFIRMED, result)
        assertNotNull(PhotoAlbumStorage.existingPhoto(dir,key))
    }

    @Test
    fun confirmedIndexIsRemovedBeforeReferenceCheckAndUnlink() = withDir { dir ->
        val key = import(dir, jpeg())
        val calls = mutableListOf<String>()
        val result = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, {
                assertNotNull(PhotoAlbumStorage.existingPhoto(dir,key))
                calls += "delete"
                true
            }, {
                assertEquals(listOf("delete"), calls)
                calls += "references"
                false
            }, {
                calls += "unlink"
                PhotoAlbumStorage.unlinkImported(dir,key)
            })
        }
        assertEquals(DeleteResult.DELETED, result)
        assertEquals(listOf("delete","references","unlink"), calls)
        assertNull(PhotoAlbumStorage.existingPhoto(dir,key))
        assertTrue(dir.listFiles()!!.isEmpty())
    }

    @Test
    fun sharedLegacyAndFailedReferenceChecksNeverUnlink() = withDir { dir ->
        val key = import(dir, jpeg())
        val shared = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, { true }, { true }, { error("must not unlink shared") })
        }
        val legacy = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto("baby_smiling", { true }, { error("must not inspect legacy") },
                { error("must not unlink legacy") })
        }
        val uncertain = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, { true }, { throw IOException("reference read failed") },
                { error("must not unlink without reference proof") })
        }
        assertEquals(DeleteResult.INDEX_REMOVED_SHARED, shared)
        assertEquals(DeleteResult.INDEX_REMOVED_LEGACY, legacy)
        assertEquals(DeleteResult.INDEX_REMOVED_FILE_RETAINED, uncertain)
        assertNotNull(PhotoAlbumStorage.existingPhoto(dir,key))
    }

    @Test
    fun unlinkFailureDoesNotClaimCompleteDeletion() = withDir { dir ->
        val key = import(dir, jpeg())
        val result = runBlocking {
            PhotoAlbumStorage.removeIndexedPhoto(key, { true }, { false }, { false })
        }
        assertEquals(DeleteResult.INDEX_REMOVED_FILE_RETAINED, result)
        assertNotNull(PhotoAlbumStorage.existingPhoto(dir,key))
    }

}
