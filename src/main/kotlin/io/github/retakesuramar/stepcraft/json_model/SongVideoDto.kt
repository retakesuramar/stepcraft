package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class SongVideoDto(
    val sources: List<VideoSourceDto>,
    val chartOffset: Double = 0.0,
    val overallSpeedMod: Double = 1.0,
    val videoOffset: Double = 0.0,
    val loop: Boolean = true
)
