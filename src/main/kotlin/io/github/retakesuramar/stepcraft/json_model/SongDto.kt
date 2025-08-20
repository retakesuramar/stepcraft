package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class SongDto(
    val id: String,
    val source: SimfileSourceDto,
    val groups: Map<String,String>,
    val titleOverride: String? = null,
    val artistOverride: String? = null,
    val genreOverride: String? = null,
    val audioFromOtherSource: SimfileSourceDto? = null,
    val videoOverride: SongVideoDto? = null,
    val introVideo: IntroVideoDto? = null
)
