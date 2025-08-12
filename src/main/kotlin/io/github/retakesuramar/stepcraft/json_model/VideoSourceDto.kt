package io.github.retakesuramar.stepcraft.json_model

import io.github.retakesuramar.stepcraft.json_model.VideoSourceType
import kotlinx.serialization.Serializable

@Serializable
data class VideoSourceDto(
    val sourceType: VideoSourceType,
    val url: String?,
    val videoPack: String?,
    val videoName: String?,
    val otherSimfile: SimfileSourceDto?,
    val speedMod: Double?,
    val cuts: List<List<Double>>?,
    val makeSeamless: Boolean = false
) {
    fun hasSameSourceAs(other: VideoSourceDto) = when(sourceType) {
        VideoSourceType.HOSTED_VIDEO -> url == other.url
        VideoSourceType.STOCK -> ((videoPack == other.videoPack) && (videoName == other.videoName))
        VideoSourceType.OTHER_SIMFILE -> otherSimfile == other.otherSimfile
    }
}
