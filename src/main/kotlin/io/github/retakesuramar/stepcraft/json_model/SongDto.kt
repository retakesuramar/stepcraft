package io.github.retakesuramar.stepcraft.json_model

import kotlinx.serialization.Serializable

@Serializable
data class SongDto(
    val id: String,
    val source: SimfileSourceDto,
    val groups: Map<String,String>,
    val titleOverride: String?,
    val artistOverride: String?,
    val genreOverride: String?,
    val audioFromOtherSource: SimfileSourceDto?,
    val videoOverride: SongVideoDto?,
    val introVideo: IntroVideoDto?,
    val convertChart: ConvertChartDto?
)
