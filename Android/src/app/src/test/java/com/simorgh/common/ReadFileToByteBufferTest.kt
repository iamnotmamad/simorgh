package com.simorgh.common

import java.io.File
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadFileToByteBufferTest {

    @Test
    fun readFileToByteBuffer_existingFile_returnsRewoundDirectBuffer() {
        val file = File.createTempFile("simorgh-buffer", ".bin")
        try {
            val expected = byteArrayOf(0, 1, 2, 127, -128, -1)
            file.writeBytes(expected)

            val buffer = readFileToByteBuffer(file)

            assertNotNull(buffer)
            buffer!!
            assertTrue(buffer.isDirect)
            assertEquals(0, buffer.position())
            assertEquals(expected.size, buffer.limit())
            assertEquals(expected.size, buffer.capacity())
            val actual = ByteArray(buffer.remaining())
            buffer.get(actual)
            assertArrayEquals(expected, actual)
        } finally {
            file.delete()
        }
    }

    @Test
    fun readFileToByteBuffer_emptyFile_returnsZeroCapacityBuffer() {
        val file = File.createTempFile("simorgh-empty", ".bin")
        try {
            val buffer = readFileToByteBuffer(file)

            assertNotNull(buffer)
            buffer!!
            assertEquals(0, buffer.position())
            assertEquals(0, buffer.limit())
            assertEquals(0, buffer.capacity())
        } finally {
            file.delete()
        }
    }

    @Test
    fun readFileToByteBuffer_missingFile_returnsNull() {
        val directory = File.createTempFile("simorgh-missing", "")
        try {
            assertTrue(directory.delete())
            assertTrue(directory.mkdir())
            val missing = File(directory, "missing.bin")

            assertNull(readFileToByteBuffer(missing))
        } finally {
            directory.delete()
        }
    }

    @Test
    fun readFileToByteBuffer_directory_returnsNull() {
        val directory = File.createTempFile("simorgh-directory", "")
        try {
            assertTrue(directory.delete())
            assertTrue(directory.mkdir())

            assertNull(readFileToByteBuffer(directory))
        } finally {
            directory.delete()
        }
    }
}
