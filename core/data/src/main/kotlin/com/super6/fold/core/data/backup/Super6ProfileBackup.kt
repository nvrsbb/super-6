package com.super6.fold.core.data.backup

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class Super6ProfileBackup(
    val schemaVersion: Int = 1,
    val exportedAtEpochMs: Long,
    val deviceModel: String,
    val oneUiVersion: String,
    val disabledSystemPackages: List<String>,
    val settings: Map<String, String> = emptyMap(),
)

object ProfileBackupCodec {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(backup: Super6ProfileBackup): String = json.encodeToString(backup)

    fun decode(rawJson: String): Result<Super6ProfileBackup> =
        runCatching { json.decodeFromString<Super6ProfileBackup>(rawJson) }
}
