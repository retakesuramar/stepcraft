package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
enum class VideoSourceType {
    HOSTED_VIDEO, STOCK, OTHER_SIMFILE
}
