package io.github.retakesuramar.stepcraft.domain_model

data class SongVideo(
    val sources: List<VideoSource>,
    val chartOffset: Double = 0.0,
    val overallSpeedMod: Double = 1.0,
    val videoOffset: Double = 0.0,
    val loop: Boolean = true
)
