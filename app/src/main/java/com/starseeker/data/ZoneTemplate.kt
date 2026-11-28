package com.starseeker.data

import kotlinx.serialization.Serializable

@Serializable
data class ZoneTemplate(
    val id: String,
    val name: String,
    val environmentHint: String = "any"
)
