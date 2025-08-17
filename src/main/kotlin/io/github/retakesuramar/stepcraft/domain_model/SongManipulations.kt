package io.github.retakesuramar.stepcraft.domain_model

import java.nio.file.Path

data class SongManipulations(
    val titleOverride: String?,
    val artistOverride: String?,
    val genreOverride: String?,
    val audioFromOtherSource: Path?,
    val videoOverride: VideoOverride?
) {
    data class VideoOverride(
        val videoFromOtherSource: Path,
        val chartOffset: Double = 0.0,
        val overallSpeedMod: Double = 1.0,
        val loop: Boolean = true,
        val stretch: Boolean = true
    )

    companion object {
        fun fromSong(song: Song, audioFromOtherSource: Path?, videoFromOtherSource: Path?) = SongManipulations(
            titleOverride = song.titleOverride,
            artistOverride = song.artistOverride,
            genreOverride = song.genreOverride,
            audioFromOtherSource = audioFromOtherSource,
            videoOverride = song.videoOverride?.let {
                VideoOverride(
                    videoFromOtherSource = videoFromOtherSource!!,
                    chartOffset = it.chartOffset,
                    overallSpeedMod = it.overallSpeedMod,
                    loop = it.loop,
                    stretch = it.stretch
                )
            }
        )
    }
}
