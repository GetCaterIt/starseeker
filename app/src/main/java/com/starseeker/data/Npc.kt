package com.starseeker.data

import kotlinx.serialization.Serializable

@Serializable
data class Npc(
    val id: String,
    val name: String,
    val role: String,
    val dialogue: List<String> = emptyList()
)
