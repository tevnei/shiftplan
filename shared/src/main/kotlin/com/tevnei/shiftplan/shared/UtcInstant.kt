package com.tevnei.shiftplan.shared

import java.time.Instant
import java.time.format.DateTimeParseException
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** An instant serialized as an ISO-8601 UTC timestamp ending in `Z`. */
@Serializable(with = UtcInstantSerializer::class)
@JvmInline
value class UtcInstant(val value: Instant) {
    init {
        require(value in FIRST_MINUTE..LAST_MINUTE) { "UTC year must be 0000 through 9999" }
        require(value.nano == 0 && value.epochSecond % SECONDS_PER_MINUTE == 0L) {
            "UTC timestamps must have whole-minute precision"
        }
    }

    companion object {
        fun parse(value: String): UtcInstant {
            require(value.endsWith("Z")) { "UTC timestamps must end with Z" }
            return UtcInstant(Instant.parse(value))
        }
    }

    override fun toString(): String = value.toString()
}

private val FIRST_MINUTE = Instant.parse("0000-01-01T00:00:00Z")
private val LAST_MINUTE = Instant.parse("9999-12-31T23:59:00Z")
private const val SECONDS_PER_MINUTE = 60L

object UtcInstantSerializer : KSerializer<UtcInstant> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("UtcInstant", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: UtcInstant) {
        encoder.encodeString(value.toString())
    }

    override fun deserialize(decoder: Decoder): UtcInstant {
        val encoded = decoder.decodeString()
        return try {
            UtcInstant.parse(encoded)
        } catch (exception: DateTimeParseException) {
            throw SerializationException("Invalid UTC timestamp", exception)
        } catch (exception: IllegalArgumentException) {
            throw SerializationException(exception.message ?: "Invalid UTC timestamp", exception)
        }
    }
}
