package com.example.data.network

import com.squareup.moshi.FromJson
import com.squareup.moshi.JsonQualifier
import com.squareup.moshi.JsonReader
import com.squareup.moshi.JsonWriter
import com.squareup.moshi.ToJson

@Retention(AnnotationRetention.RUNTIME)
@JsonQualifier
annotation class LenientLong

@Retention(AnnotationRetention.RUNTIME)
@JsonQualifier
annotation class LenientBoolean

/**
 * Handles PostgreSQL BIGINT fields serialized as numeric strings (e.g. "1048576")
 * by node-pg as well as standard JSON numbers and nulls.
 */
class LenientLongAdapter {
    @FromJson
    @LenientLong
    fun fromJson(reader: JsonReader): Long? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> reader.nextNull()
            JsonReader.Token.NUMBER, JsonReader.Token.STRING -> {
                val raw = reader.nextString().trim()
                if (raw.isEmpty()) null
                else raw.toLongOrNull() ?: raw.toDoubleOrNull()?.toLong()
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, @LenientLong value: Long?) {
        if (value == null) {
            writer.nullValue()
        } else {
            writer.value(value)
        }
    }
}

/**
 * Handles PostgreSQL INTEGER boolean flags (e.g. 1/0 returned by POST /folders/quick-drop)
 * as well as standard JSON booleans, numeric strings, and nulls.
 */
class LenientBooleanAdapter {
    @FromJson
    @LenientBoolean
    fun fromJson(reader: JsonReader): Boolean? {
        return when (reader.peek()) {
            JsonReader.Token.NULL -> reader.nextNull()
            JsonReader.Token.BOOLEAN -> reader.nextBoolean()
            JsonReader.Token.NUMBER -> {
                val raw = reader.nextString().trim()
                (raw.toDoubleOrNull() ?: 0.0) != 0.0
            }
            JsonReader.Token.STRING -> {
                val raw = reader.nextString().trim().lowercase()
                when (raw) {
                    "true", "1", "yes" -> true
                    "false", "0", "no", "" -> false
                    else -> null
                }
            }
            else -> {
                reader.skipValue()
                null
            }
        }
    }

    @ToJson
    fun toJson(writer: JsonWriter, @LenientBoolean value: Boolean?) {
        if (value == null) {
            writer.nullValue()
        } else {
            writer.value(value)
        }
    }
}
