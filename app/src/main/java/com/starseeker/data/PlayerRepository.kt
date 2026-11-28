package com.starseeker.data

import android.content.Context
import kotlinx.serialization.json.Json
import kotlinx.serialization.encodeToString
import kotlinx.serialization.decodeFromString

object PlayerRepository {
    private const val PREFS = "starseeker_player"
    private const val KEY = "state"

    fun load(context: Context): PlayerState {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val json = prefs.getString(KEY, null) ?: return PlayerState()
        return try {
            Json.decodeFromString<PlayerState>(json)
        } catch (e: Exception) {
            PlayerState()
        }
    }

    fun save(context: Context, state: PlayerState) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY, Json.encodeToString(state)).apply()
    }
}
