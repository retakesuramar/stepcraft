package io.github.retakesuramar.stepcraft.domain_model

data class VideoSource(
    val origin: VideoSourceOrigin,
    val cuts: List<Cut>?,
    val includeEndOfVideo: Boolean = true,
    val makeSeamless: Boolean = false,
    val speedMod: Double = 0.0
)
