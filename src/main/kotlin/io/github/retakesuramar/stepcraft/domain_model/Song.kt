package io.github.retakesuramar.stepcraft.domain_model

data class Song(
    val id: String,
    val source: SimfileSource,
    val groups: Map<String,String>,
    val titleOverride: String?,
    val artistOverride: String?,
    val genreOverride: String?,
    val audioFromOtherSource: SimfileSource?,
    val videoOverride: SongVideo?,
    val introVideo: IntroVideo?,
    val convertChart: ConvertChart?
)
