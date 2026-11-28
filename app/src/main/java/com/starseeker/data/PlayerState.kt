package com.starseeker.data

import kotlinx.serialization.Serializable

@Serializable
data class PlayerState(
    var alignment: Int = 0,
    var inventory: MutableList<String> = mutableListOf(),
    var storyFlags: StoryFlags = StoryFlags(),
    var locationContext: LocationContext = LocationContext()
)

@Serializable
data class StoryFlags(
    var talkedToSampson: Boolean = false,
    var evidenceSlateFound: Boolean = false
)

@Serializable
data class LocationContext(
    var realLat: Double = 0.0,
    var realLon: Double = 0.0,
    var environmentType: String = "unknown"
)
