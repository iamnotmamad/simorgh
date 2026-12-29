package com.simorgh.common

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class WavParserTest {

    @Test
    fun parseWavPcm_canonicalWav_returnsMetadata() {
        val data = pcm16(100, -100, 200)
        val wav = parseWavPcm(wavBytes(data = data))

        assertNotNull(wav)
        wav!!
        assertEquals(1, wav.channels)
        assertEquals(16_000, wav.sampleRate)
        assertEquals(16, wav.bitDepth)
        assertEquals(44, wav.dataOffset)
        assertEquals(data.size, wav.dataLength)
    }

    @Test
    fun parseWavPcm_extraChunkBeforeData_skipsChunk() {
        val data = pcm16(10, 20)
        val bytes = wavBytes(
            data = data,
            chunksBeforeData = listOf(chunk("LIST", byteArrayOf(1, 2, 3, 4))),
        )
        val wav = parseWavPcm(bytes)

        assertNotNull(wav)
        wav!!
        assertEquals(56, wav.dataOffset)
        assertEquals(data.size, wav.dataLength)
    }

    @Test
    fun parseWavPcm_oddChunkBeforeData_skipsPadByte() {
        val data = pcm16(10, 20)
        val bytes = wavBytes(
            data = data,
            chunksBeforeData = listOf(chunk("JUNK", byteArrayOf(1, 2, 3))),
        )
        val wav = parseWavPcm(bytes)

        assertNotNull(wav)
        wav!!
        assertEquals(56, wav.dataOffset)
        assertEquals(data.size, wav.dataLength)
    }

    @Test
    fun parseWavPcm_extensiblePcmFmt_isAccepted() {
        val wav = parseWavPcm(wavBytes(data = pcm16(1), extensible = true))

        assertNotNull(wav)
        assertEquals(16, wav!!.bitDepth)
    }

    @Test
    fun parseWavPcm_nonPcmFmt_returnsNull() {
        assertNull(parseWavPcm(wavBytes(data = pcm16(1), audioFormat = 3)))
    }

    @Test
    fun parseWavPcm_truncatedData_clampsDataLength() {
        val data = pcm16(10, 20)
        val bytes = wavBytes(data = data, declaredDataLength = data.size + 100)
        val wav = parseWavPcm(bytes)

        assertNotNull(wav)
        assertEquals(data.size, wav!!.dataLength)
    }

    @Test
    fun parseWavPcm_invalidHeader_returnsNull() {
        val bytes = wavBytes(data = pcm16(1))
        bytes[0] = 'X'.code.toByte()

        assertNull(parseWavPcm(bytes))
    }

    @Test
    fun decodeWavToMono16_stereo16Bit_averagesChannels() {
        val bytes = wavBytes(
            data = pcm16(1_000, -500, 300, 100),
            channels = 2,
        )
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(250, 200),
            decodeWavToMono16(bytes, wav),
        )
    }

    @Test
    fun decodeWavToMono16_8Bit_usesUnsignedCenter128() {
        val bytes = wavBytes(
            data = byteArrayOf(0, 128.toByte(), 255.toByte()),
            bitDepth = 8,
        )
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(-32_768, 0, 32_512),
            decodeWavToMono16(bytes, wav),
        )
    }

    @Test
    fun decodeWavToMono16_24Bit_decodesSignedLittleEndian() {
        val bytes = wavBytes(
            data = byteArrayOf(
                0x56, 0x34, 0x12,
                0x00, 0x00, 0x80.toByte(),
            ),
            bitDepth = 24,
        )
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(0x1234, -32_768),
            decodeWavToMono16(bytes, wav),
        )
    }

    @Test
    fun decodeWavToMono16_32Bit_decodesSignedLittleEndian() {
        val bytes = wavBytes(
            data = byteArrayOf(
                0x78, 0x56, 0x34, 0x12,
                0x00, 0x00, 0x00, 0x80.toByte(),
            ),
            bitDepth = 32,
        )
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(0x1234, -32_768),
            decodeWavToMono16(bytes, wav),
        )
    }

    @Test
    fun decodeWavToMono16_incompleteTrailingFrame_isDropped() {
        val data = pcm16(100, 200) + byteArrayOf(0x7F)
        val bytes = wavBytes(data = data)
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(100, 200),
            decodeWavToMono16(bytes, wav),
        )
    }

    @Test
    fun decodeWavToMono16_maxFrames_capsOutput() {
        val bytes = wavBytes(data = pcm16(100, 200, 300))
        val wav = parseWavPcm(bytes)!!

        assertArrayEquals(
            shortArrayOf(100, 200),
            decodeWavToMono16(bytes, wav, maxFrames = 2),
        )
    }

    private fun wavBytes(
        data: ByteArray,
        channels: Int = 1,
        sampleRate: Int = 16_000,
        bitDepth: Int = 16,
        audioFormat: Int = 1,
        extensible: Boolean = false,
        chunksBeforeData: List<ByteArray> = emptyList(),
        declaredDataLength: Int = data.size,
    ): ByteArray {
        val fmt = fmtChunk(
            channels = channels,
            sampleRate = sampleRate,
            bitDepth = bitDepth,
            audioFormat = if (extensible) 0xFFFE else audioFormat,
            extensible = extensible,
        )
        val body = "WAVE".toByteArray(Charsets.US_ASCII) +
            fmt +
            chunksBeforeData.fold(ByteArray(0)) { acc, chunk -> acc + chunk } +
            chunk("data", data, declaredSize = declaredDataLength)
        return "RIFF".toByteArray(Charsets.US_ASCII) +
            int32Le(body.size) +
            body
    }

    private fun fmtChunk(
        channels: Int,
        sampleRate: Int,
        bitDepth: Int,
        audioFormat: Int,
        extensible: Boolean,
    ): ByteArray {
        val bytesPerSample = bitDepth / 8
        val blockAlign = channels * bytesPerSample
        var payload = int16Le(audioFormat) +
            int16Le(channels) +
            int32Le(sampleRate) +
            int32Le(sampleRate * blockAlign) +
            int16Le(blockAlign) +
            int16Le(bitDepth)
        if (extensible) {
            payload += int16Le(22) +
                int16Le(bitDepth) +
                int32Le(0) +
                byteArrayOf(
                    0x01, 0x00, 0x00, 0x00,
                    0x00, 0x00, 0x10, 0x00,
                    0x80.toByte(), 0x00, 0x00, 0xAA.toByte(),
                    0x00, 0x38, 0x9B.toByte(), 0x71,
                )
        }
        return chunk("fmt ", payload)
    }

    private fun chunk(
        id: String,
        payload: ByteArray,
        declaredSize: Int = payload.size,
    ): ByteArray {
        var result = id.toByteArray(Charsets.US_ASCII) +
            int32Le(declaredSize) +
            payload
        if (payload.size % 2 == 1 && declaredSize == payload.size) {
            result += byteArrayOf(0)
        }
        return result
    }

    private fun pcm16(vararg samples: Int): ByteArray {
        return samples.fold(ByteArray(0)) { acc, sample -> acc + int16Le(sample) }
    }

    private fun int16Le(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
        )
    }

    private fun int32Le(value: Int): ByteArray {
        return byteArrayOf(
            (value and 0xFF).toByte(),
            ((value shr 8) and 0xFF).toByte(),
            ((value shr 16) and 0xFF).toByte(),
            ((value shr 24) and 0xFF).toByte(),
        )
    }
}
