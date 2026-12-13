package com.simorgh

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.simorgh.proto.BenchmarkResults
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

object BenchmarkResultsSerializer : Serializer<BenchmarkResults> {
  override val defaultValue: BenchmarkResults = BenchmarkResults.getDefaultInstance()

  override suspend fun readFrom(input: InputStream): BenchmarkResults {
    try {
      return BenchmarkResults.parseFrom(input)
    } catch (exception: InvalidProtocolBufferException) {
      throw CorruptionException("Cannot read proto.", exception)
    }
  }

  override suspend fun writeTo(t: BenchmarkResults, output: OutputStream) = t.writeTo(output)
}

