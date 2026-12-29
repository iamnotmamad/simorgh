package com.simorgh.common

import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Minimal RIFF/WAVE parser for attached .wav files.
 *
 * The previous code assumed the canonical 44-byte header (fmt chunk of exactly 16 bytes
 * immediately followed by the data chunk). Real-world wav files routinely break that
 * assumption: recorders and editors insert LIST/INFO, fact, bext or cue chunks before the
 * data chunk, and WAVE_FORMAT_EXTENSIBLE files carry a 40-byte fmt chunk. With a fixed
 * 44-byte offset those files decoded as noise (metadata bytes played as audio, real audio
 * shifted), and trailing chunks after the data chunk were played as a burst of noise at
 * the end. Non-PCM wav files (IEEE float, A-law, MP3-in-WAV) were silently decoded as if
 * they were 16-bit PCM.
 *
 * This file is intentionally free of Android dependencies so it can be unit tested on
 * the JVM.
 */
data class WavPcm(
  val channels: Int,
  val sampleRate: Int,
  val bitDepth: Int,
  /** Offset of the first audio byte inside the source array. */
  val dataOffset: Int,
  /** Number of audio bytes, already clamped to what is actually present. */
  val dataLength: Int,
)

/**
 * Walks the RIFF chunk list and returns the PCM format plus the location of the data
 * chunk, or null if the bytes are not a supported PCM wav file.
 */
fun parseWavPcm(bytes: ByteArray): WavPcm? {
  // RIFF header: "RIFF" + size + "WAVE", then sub-chunks.
  if (bytes.size < 12) return null
  if (!bytes.hasAsciiAt(0, "RIFF") || !bytes.hasAsciiAt(8, "WAVE")) return null

  val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
  var channels = 0
  var sampleRate = 0
  var bitDepth = 0
  var dataOffset = -1
  var dataLength = 0

  var offset = 12
  while (offset + 8 <= bytes.size) {
    val chunkSize = buffer.getInt(offset + 4).toLong() and 0xFFFF_FFFFL
    val payloadStart = offset + 8
    val available = (bytes.size - payloadStart).toLong()
    when {
      bytes.hasAsciiAt(offset, "fmt ") -> {
        if (chunkSize < 16 || available < 16) return null
        val audioFormat = buffer.getShort(payloadStart).toInt() and 0xFFFF
        channels = buffer.getShort(payloadStart + 2).toInt() and 0xFFFF
        sampleRate = buffer.getInt(payloadStart + 4)
        bitDepth = buffer.getShort(payloadStart + 14).toInt() and 0xFFFF
        val isPcm =
          when (audioFormat) {
            1 -> true // WAVE_FORMAT_PCM
            // WAVE_FORMAT_EXTENSIBLE: the real format is the first two bytes of the
            // SubFormat GUID at fmt offset 24.
            0xFFFE ->
              chunkSize >= 40 &&
                available >= 26 &&
                (buffer.getShort(payloadStart + 24).toInt() and 0xFFFF) == 1
            else -> false
          }
        if (!isPcm) return null
      }
      bytes.hasAsciiAt(offset, "data") -> {
        if (dataOffset < 0) {
          dataOffset = payloadStart
          // The declared size can exceed what we actually read (bounded read of a long
          // file, or a truncated download); clamp instead of trusting it. A declared
          // size of 0xFFFFFFFF is used by some streaming writers for "to end of file".
          dataLength = minOf(chunkSize, available).toInt()
        }
      }
    }
    if (chunkSize > available) {
      // Declared chunk runs past the bytes we have; nothing valid can follow it.
      break
    }
    // Chunks are word-aligned: an odd-sized chunk is followed by a pad byte.
    offset = payloadStart + chunkSize.toInt() + (chunkSize.toInt() and 1)
  }

  if (dataOffset < 0) return null
  // Sanity-check the header values before they are used for allocations and trimming.
  // A corrupt header can otherwise claim e.g. a 2 GHz sample rate and overflow the
  // max-samples computation.
  if (channels !in 1..8 || sampleRate !in 1..384_000 || bitDepth !in listOf(8, 16, 24, 32)) {
    return null
  }
  return WavPcm(
    channels = channels,
    sampleRate = sampleRate,
    bitDepth = bitDepth,
    dataOffset = dataOffset,
    dataLength = dataLength,
  )
}

/**
 * Decodes the PCM payload described by [wav] to mono 16-bit samples, averaging channels.
 * Supports 8-bit (unsigned), 16, 24 and 32-bit (signed, little-endian) PCM. A trailing
 * partial frame is dropped.
 */
fun decodeWavToMono16(bytes: ByteArray, wav: WavPcm, maxFrames: Int = Int.MAX_VALUE): ShortArray {
  val bytesPerSample = wav.bitDepth / 8
  val frameSize = bytesPerSample * wav.channels
  // Cap the decode itself, not just the result: a long low-rate file used to
  // allocate tens of millions of samples here (and far more when resampled
  // up to 16 kHz) before the caller trimmed it to the clip limit, OOM-ing
  // on a file whose first seconds were all that would ever be used.
  val frames = minOf(wav.dataLength / frameSize, maxFrames.coerceAtLeast(0))
  val mono = ShortArray(frames)
  for (frame in 0 until frames) {
    var sum = 0
    for (channel in 0 until wav.channels) {
      val pos = wav.dataOffset + frame * frameSize + channel * bytesPerSample
      sum +=
        when (wav.bitDepth) {
          // 8-bit PCM is unsigned, centered on 128.
          8 -> ((bytes[pos].toInt() and 0xFF) - 128) * 256
          16 -> (bytes[pos].toInt() and 0xFF) or (bytes[pos + 1].toInt() shl 8)
          // Keep the top 16 bits of the 24/32-bit sample.
          24 -> (bytes[pos + 1].toInt() and 0xFF) or (bytes[pos + 2].toInt() shl 8)
          else -> (bytes[pos + 2].toInt() and 0xFF) or (bytes[pos + 3].toInt() shl 8)
        }
    }
    mono[frame] = (sum / wav.channels).toShort()
  }
  return mono
}

private fun ByteArray.hasAsciiAt(offset: Int, text: String): Boolean {
  if (offset + text.length > size) return false
  for (i in text.indices) {
    if (this[offset + i] != text[i].code.toByte()) return false
  }
  return true
}
