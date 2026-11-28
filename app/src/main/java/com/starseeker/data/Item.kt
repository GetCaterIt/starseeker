package com.starseeker.data

import kotlinx.serialization.Serializable

@Serializable
data class Item(
    val id: String,
    val name: String,
    val description: String,
    val alignmentImpact: Int = 0
)
