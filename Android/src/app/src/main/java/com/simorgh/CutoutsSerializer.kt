package com.simorgh

import androidx.datastore.core.CorruptionException
import androidx.datastore.core.Serializer
import com.simorgh.proto.CutoutCollection
import com.google.protobuf.InvalidProtocolBufferException
import java.io.InputStream
import java.io.OutputStream

object CutoutsSerializer : Serializer<CutoutCollection> {
  override val defaultValue: CutoutCollection = CutoutCollection.getDefaultInstance()

  override suspend fun readFrom(input: InputStream): CutoutCollection {
    try {
      return CutoutCollection.parseFrom(input)
    } catch (exception: InvalidProtocolBufferException) {
      throw CorruptionException("Cannot read proto.", exception)
    }
  }

  override suspend fun writeTo(t: CutoutCollection, output: OutputStream) = t.writeTo(output)
}

