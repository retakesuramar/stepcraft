package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.Cut
import io.github.retakesuramar.stepcraft.domain_model.IntroVideo
import io.github.retakesuramar.stepcraft.domain_model.LibraryConfigDO
import io.github.retakesuramar.stepcraft.domain_model.PrefixRule
import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.Song
import io.github.retakesuramar.stepcraft.domain_model.SongVideo
import io.github.retakesuramar.stepcraft.domain_model.VideoSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import io.github.retakesuramar.stepcraft.json_model.LibraryConfigDto
import io.github.retakesuramar.stepcraft.json_model.SimfileSourceDto
import io.github.retakesuramar.stepcraft.json_model.SimfileSourceType
import io.github.retakesuramar.stepcraft.json_model.SongVideoDto
import io.github.retakesuramar.stepcraft.json_model.VideoSourceDto
import io.github.retakesuramar.stepcraft.json_model.VideoSourceType

object LibraryConfigMapper {
    private val logger = getLogger(this)

    private fun mapSimfileSource(dto: SimfileSourceDto, songId: String) = when (dto.sourceType) {
        SimfileSourceType.ZIV -> SimfileSource.ZivSource(dto.zivId ?: logAndError("zivId must not be null for song $songId"))
        SimfileSourceType.ZIV_CUSTOM -> SimfileSource.ZivCustomSource(dto.zivId ?: logAndError("zivId must not be null for song $songId"))
        SimfileSourceType.DDRUK -> SimfileSource.DdrukSource(
            packName = dto.ddrukPackName ?: logAndError("ddrukPackName must not be null for song $songId"),
            songName = dto.ddrukSongName ?: logAndError("ddrukSongName must not be null for song $songId")
        )
    }

    private fun mapVideoSource(videoSourceDto: VideoSourceDto, songId: String) = when (videoSourceDto.sourceType) {
        VideoSourceType.HOSTED_VIDEO -> VideoSourceOrigin.HostedVideoSource(videoSourceDto.url ?: logAndError("video url must not be null for song $songId"))
        VideoSourceType.STOCK -> VideoSourceOrigin.StockVideoSource(
            videoPack = videoSourceDto.videoPack ?: logAndError("videoPack must not be null for song $songId"),
            videoName = videoSourceDto.videoName ?: logAndError("videoName must not be null for song $songId")
        )
        VideoSourceType.OTHER_SIMFILE -> VideoSourceOrigin.SimfileVideoSource(videoSourceDto.otherSimfile?.let{mapSimfileSource(it, songId)} ?: logAndError("otherSimfile must not be null for song $songId"))
    }.let {
        VideoSource(
            origin = it,
            cuts = videoSourceDto.cuts?.map{ cut ->
                if (cut.size == 2)
                    Cut(cut[0], cut[1])
                else
                    logAndError("A cut does not have length 2 for song $songId")
            },
            includeEndOfVideo = videoSourceDto.includeEndOfVideo,
            makeSeamless = videoSourceDto.makeSeamless
        )
    }

    private fun mapSongVideo(songVideoDto: SongVideoDto, songId: String) = SongVideo(
        sources = songVideoDto.sources.map{mapVideoSource(it, songId)},
        chartOffset = songVideoDto.chartOffset,
        overallSpeedMod = songVideoDto.overallSpeedMod,
        loop = songVideoDto.loop,
        stretch = songVideoDto.stretch
    )

    fun mapDtoToDomain(libraryConfigDto: LibraryConfigDto): LibraryConfigDO {
        val songs = libraryConfigDto.songs.map { songDto ->
            Song(
                id = songDto.id,
                source = mapSimfileSource(songDto.source, songDto.id),
                groups = songDto.groups,
                titleOverride = songDto.titleOverride,
                artistOverride = songDto.artistOverride,
                genreOverride = songDto.genreOverride,
                audioFromOtherSource = songDto.audioFromOtherSource?.let{mapSimfileSource(it, songDto.id)},
                videoOverride = songDto.videoOverride?.let{mapSongVideo(it, songDto.id)},
                introVideo = songDto.introVideo?.let{IntroVideo(it.offset)}
            )
        }
        return LibraryConfigDO(
            fileStructureVersion = libraryConfigDto.fileStructureVersion,
            songs = songs,
            stockVideoPackDependencies = libraryConfigDto.stockVideoPackDependencies,
            defaultGroupDimension = libraryConfigDto.defaultGroupDimension,
            prefixRules = libraryConfigDto.prefixRules.map{
                PrefixRule(it.groupDimension, it.group, it.prefix)
            }
        )
    }

    private fun logAndError(message: String): Nothing {
        logger.error(message)
        error(message)
    }
}
