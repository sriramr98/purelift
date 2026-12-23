package com.purelift.core.backup

import com.purelift.core.model.PoseTag
import com.purelift.core.model.ProgressPhoto
import com.purelift.core.model.RoutineFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class BackupZipTest {

    @Test
    fun roundTripsSnapshotAndPhotos() {
        val srcPhotos = createTempDir("purelift_src")
        val dstPhotos = createTempDir("purelift_dst")
        try {
            File(srcPhotos, "sample.jpg").writeBytes(byteArrayOf(1, 2, 3, 4, 5))
            val snap = BackupSnapshot(
                schemaVersion = 1,
                folders = listOf(RoutineFolder("f1", "Upper/Lower")),
                progressPhotos = listOf(ProgressPhoto("p1", 1234L, "sample.jpg", PoseTag.FRONT)),
            )

            val out = ByteArrayOutputStream()
            BackupManager.writeZip(snap, srcPhotos, out)
            val restored = BackupManager.readZip(ByteArrayInputStream(out.toByteArray()), dstPhotos)

            assertEquals("Upper/Lower", restored.folders.first().name)
            assertEquals("sample.jpg", restored.progressPhotos.first().relativeFilePath)
            assertTrue(File(dstPhotos, "sample.jpg").exists())
            assertEquals(5, File(dstPhotos, "sample.jpg").readBytes().size)
        } finally {
            srcPhotos.deleteRecursively()
            dstPhotos.deleteRecursively()
        }
    }

    @Test(expected = SecurityException::class)
    fun rejectsZipSlipPathTraversal() {
        val dstPhotos = createTempDir("purelift_slip")
        try {
            val out = ByteArrayOutputStream()
            ZipOutputStream(out).use { zos ->
                zos.putNextEntry(ZipEntry(BackupManager.SNAPSHOT_ENTRY))
                zos.write("""{"schemaVersion":1}""".toByteArray())
                zos.closeEntry()
                zos.putNextEntry(ZipEntry("progress_photos/../../evil.txt"))
                zos.write("bad".toByteArray())
                zos.closeEntry()
            }
            BackupManager.readZip(ByteArrayInputStream(out.toByteArray()), dstPhotos)
        } finally {
            dstPhotos.deleteRecursively()
        }
    }
}
