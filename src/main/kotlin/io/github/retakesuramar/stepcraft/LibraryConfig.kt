package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import io.github.retakesuramar.stepcraft.json_model.LibraryConfigDto
import io.github.retakesuramar.stepcraft.json_model.SimfileSourceDto
import io.github.retakesuramar.stepcraft.json_model.SimfileSourceType
import io.github.retakesuramar.stepcraft.json_model.VideoSourceDto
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
        }
        val libraryConfig = Json.decodeFromString<LibraryConfigDto>(linesWithoutComments.joinToString("\n"))
        return if (specificIds.isNotEmpty()) {
            libraryConfig.copy(
                songs = libraryConfig.songs.filter { specificIds.contains(it.id) }
            )
        } else libraryConfig
    }

    fun getSimfilesToDownload(): List<SimfileSource> {
        val resultSet = mutableSetOf<SimfileSource>()
        for (song in config.songs) {
            resultSet.add(song.source)
            if (song.audioFromOtherSource != null) {
                resultSet.add(song.audioFromOtherSource)
            }
            val fromVideos = song.videoOverride?.sources?.map{it.origin}?.filterIsInstance<VideoSourceOrigin.SimfileVideoSource>()?.map{it.otherSimfile}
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

    fun getAllSongDirectoryPairs() = config.songs.map{Pair(it.groups[config.defaultGroupDimension]!!,it.id)}

    fun getDefaultGroupDimension() = config.defaultGroupDimension

    fun checkGroupDimensionIsValid(groupDimension: String): Boolean {
        val wrongSong = config.songs.firstOrNull{!it.groups.contains(groupDimension)}
        if (wrongSong != null) {
            logger.error("Song ${wrongSong.id} has no group for dimension $groupDimension")
        }
        return (wrongSong != null)
    }

    fun getSongDirectoryStructure(groupDimension: String) = config.songs
        .associate { song ->
            song.groups[groupDimension]!! to Pair(song.id, song.source)
        }

    fun checkIfNeedToDuplicate(sources: Set<SimfileSource>): Set<SimfileSource> {
        val result = mutableSetOf<SimfileSource>()
        config.songs.forEach { song ->
            val linkedSimfiles = song.videoOverride?.sources
                ?.map{it.origin}
                ?.filterIsInstance<VideoSourceOrigin.SimfileVideoSource>()
                ?.map{it.otherSimfile}
                .orEmpty()
                .toMutableSet()
            if (song.audioFromOtherSource != null) {
                linkedSimfiles.add(song.audioFromOtherSource)
            }
            result.addAll(linkedSimfiles.intersect(sources))
        }
        return result.toSet()
    }
}
