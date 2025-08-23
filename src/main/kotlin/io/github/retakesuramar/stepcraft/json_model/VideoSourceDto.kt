package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class VideoSourceDto(
    val sourceType: VideoSourceType,
    val url: String? = null,
    val videoPack: String? = null,
    val videoName: String? = null,
    val otherSimfile: SimfileSourceDto? = null,
    val speedMod: Double? = null,
    val cuts: List<List<Double>>? = null,
    val includeEndOfVideo: Boolean = true,
    val makeSeamless: Boolean = false
)
