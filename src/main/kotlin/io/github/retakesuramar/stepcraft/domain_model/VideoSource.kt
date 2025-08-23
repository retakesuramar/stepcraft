package io.github.retakesuramar.stepcraft.domain_model

data class VideoSource(
    val origin: VideoSourceOrigin,
    val speedMod: Double?,
    val cuts: List<Cut>?,
    val includeEndOfVideo: Boolean = true,
    val makeSeamless: Boolean = false
)
