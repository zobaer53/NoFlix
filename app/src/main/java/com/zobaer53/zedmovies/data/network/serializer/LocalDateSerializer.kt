package com.zobaer53.zedmovies.data.network.serializer

import kotlinx.datetime.LocalDate
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KSerializer
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** TMDB dates ("2024-05-31"). Null, "" and anything unparseable decode to null. */
class LocalDateSerializer : KSerializer<LocalDate?> {
    override val descriptor: SerialDescriptor = PrimitiveSerialDescriptor(
        serialName = "LocalDate",
        kind = PrimitiveKind.STRING
    )

    override fun serialize(encoder: Encoder, value: LocalDate?) =
        encoder.encodeString(value.toString())

    @OptIn(ExperimentalSerializationApi::class)
    override fun deserialize(decoder: Decoder): LocalDate? {
        if (!decoder.decodeNotNullMark()) return decoder.decodeNull()
        val string = decoder.decodeString()
        // kotlinx-datetime throws IllegalArgumentException (DateTimeFormatException) on bad input.
        return if (string.isEmpty()) null else runCatching { LocalDate.parse(string) }.getOrNull()
    }
}
