package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.SongManipulations
import io.github.retakesuramar.stepcraft.domain_model.VideoSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import io.github.retakesuramar.stepcraft.json_model.LibraryConfigDto
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

class LibraryConfig(
    configFilePath: String,
    specificIds: List<String>
) {
    private val logger = getLogger(this)

    private val config = LibraryConfigMapper.mapDtoToDomain(parseAndFilterJson(configFilePath, specificIds))

    private fun parseAndFilterJson(configFilePath: String, specificIds: List<String>): LibraryConfigDto {
        val rawLines = Files.readAllLines(Path.of(configFilePath))
        val linesWithoutComments = rawLines.filter {
            !it.contains("//")
                || !it.substringBefore("//").isBlank()
        }.map {
            if (it.contains("//") && !it.substringAfterLast("//").contains("\"")) {
                it.substringBeforeLast("//").trimEnd()
            } else it
        }
        val libraryConfig = Json.decodeFromString<LibraryConfigDto>(linesWithoutComments.joinToString("\n"))
        return if (specificIds.isNotEmpty()) {
            libraryConfig.copy(
                songs = libraryConfig.songs.filter { specificIds.contains(it.id) }
            )
        } else libraryConfig
    }

    fun numSongs() = config.songs.size

    fun getSimfilesToDownload(): List<SimfileSource> {
        val resultSet = mutableSetOf<SimfileSource>()
        for (song in config.songs) {
            resultSet.add(song.source)
            if (song.audioFromOtherSource != null) {
                resultSet.add(song.audioFromOtherSource)
            }
            val fromVideos = song.videoOverride?.sources?.map{it.origin}?.filterIsInstance<VideoSourceOrigin.SimfileVideoSource>()?.map{it.simfileSource}
            if (fromVideos?.isEmpty() == false) {
                fromVideos.forEach {
                    resultSet.add(it)
                }
            }
        }
        return resultSet.toList()
    }

    fun getVideoSourcesToProduce(): Map<String,List<VideoSource>> {
        val resultMap = mutableMapOf<String, List<VideoSource>>()
        for (song in config.songs) {
            val videoSources = song.videoOverride?.sources.orEmpty()
            if (videoSources.isNotEmpty()) resultMap.put(song.id, videoSources)
        }
        return resultMap.toMap()
    }

    fun getVideoUrlsToDownload(videoSourcesToProduce: Map<String,List<VideoSource>>)
        = videoSourcesToProduce.values.flatten().map{it.origin}.filterIsInstance<VideoSourceOrigin.HostedVideoSource>().map{it.url}.toSet()

    fun getDefaultGroupDimension() = config.defaultGroupDimension

    fun checkGroupDimensionIsValid(groupDimension: String): Boolean {
        val wrongSong = config.songs.firstOrNull{!it.groups.contains(groupDimension)}
        if (wrongSong != null) {
            logger.error("Song ${wrongSong.id} has no group for dimension $groupDimension")
        }
        return (wrongSong == null)
    }

    fun getSongDirectoryStructure(groupDimension: String) = config.songs
        .groupBy { song -> song.groups[groupDimension]!! }
        .mapValues { (_, songs) ->
            songs.map {song -> song.id to song.source}
        }

    fun checkIfNeedToDuplicate(sources: Set<SimfileSource>): Set<SimfileSource> {
        val result = mutableSetOf<SimfileSource>()
        config.songs.forEach { song ->
            if ((song.audioFromOtherSource != null) && (sources.contains(song.audioFromOtherSource))) {
                result.add(song.audioFromOtherSource)
            }
        }
        return result.toSet()
    }

    fun getSongDirectoriesWithOverriddenVideos(
        groupDimension: String
    ) = config.songs.filter{it.videoOverride != null}
        .groupBy { it.groups[groupDimension]!! }
        .mapValues { (_, songs) ->
            songs.map{it.id}
        }

    fun getSongManipulations(
        groupDimension: String,
        pathResolver: (String,String) -> Path,
        audioResolver: (SimfileSource) -> Path?,
        videoResolver: (String) -> Path
    ) = config.songs.map { song ->
        Triple(
            song.id,
            pathResolver(song.id, song.groups[groupDimension]!!),
            SongManipulations.fromSong(
                song,
                song.audioFromOtherSource?.let{audioResolver(it)},
                song.videoOverride?.let{videoResolver(song.id)},
                config.prefixRules
            )
        )
    }

    fun getSongsWithIntroVideos(
        groupDimension: String,
        pathResolver: (String,String) -> Path
    ): List<Triple<String, Path, Double>> = config.songs.mapNotNull { song ->
        if (song.introVideo != null) {
            Triple(
                song.id,
                pathResolver(song.id, song.groups[groupDimension]!!),
                song.introVideo.offset
            )
        } else null
    }

    fun anySongHasStockVideo() = config.songs.any { song ->
        song.videoOverride?.sources?.any{
            it.origin is VideoSourceOrigin.StockVideoSource
        } == true
    }

    fun songsWithIntroVideos() = config.songs.mapNotNull { song ->
        song.introVideo?.let{song.id}
    }

    fun getRelevantStockVideoPackDependencies() = config.stockVideoPackDependencies.filter { (videoPack, _) ->
        config.songs.any { song ->
            song.videoOverride?.sources?.any {
                ((it.origin is VideoSourceOrigin.StockVideoSource) && (it.origin.videoPack == videoPack))
            } == true
        }
    }
}
