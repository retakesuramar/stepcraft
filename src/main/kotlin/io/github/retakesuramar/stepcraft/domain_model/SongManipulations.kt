package io.github.retakesuramar.stepcraft.domain_model

import java.nio.file.Path

data class SongManipulations(
    val titleOverride: ((() -> String) -> String)?,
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
        private fun getTitleOverrideWithPrefix(song: Song, prefixRules: List<PrefixRule>): ((() -> String) -> String)? {
            val prefixes = prefixRules.mapNotNull {
                if (song.groups[it.groupDimension] == it.group) it.prefix else null
            }
            if (prefixes.isEmpty() && (song.titleOverride == null)) return null
            val prefixesStr = prefixes.joinToString(" ") + " "
            return { getOriginal ->
                if (song.titleOverride == null) {
                    prefixesStr + getOriginal()
                } else {
                    prefixesStr + song.titleOverride
                }
            }
        }

        fun fromSong(
            song: Song,
            audioFromOtherSource: Path?,
            videoFromOtherSource: Path?,
            prefixRules: List<PrefixRule>
        ) = SongManipulations(
            titleOverride = getTitleOverrideWithPrefix(song, prefixRules),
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
