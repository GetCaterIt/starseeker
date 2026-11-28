package com.starseeker.data

import kotlinx.serialization.Serializable

@Serializable
data class CaseState(
    var caseId: String = "lab_murder_01",
    var missingEvidence: MutableList<String> = mutableListOf("data_slate_fragment", "containment_vial", "sensor_logs", "research_token")
)
