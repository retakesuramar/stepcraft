package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.json_model.*
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

class LibraryConfig(
    configFilePath: String,
    specificIds: List<String>
) {
    private val logger = getLogger(this)

    private val config = parseAndFilterJson(configFilePath, specificIds)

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

    private fun simfileSourceDtoToDomain(dto: SimfileSourceDto) = if (dto.sourceType == SimfileSourceType.ZIV) {
        SimfileSource.ZivSource(dto.zivId ?: logAndError("zivId must not be null"))
    } else {
        SimfileSource.DdrukSource(
            dto.ddrukPackName ?: logAndError("ddrukPackName must not be null"),
            dto.ddrukSongName ?: logAndError("ddrukSongName must not be null")
        )
    }

    fun getSimfilesToDownload(): List<SimfileSource> {
        val resultSet = mutableSetOf<SimfileSource>()
        for (song in config.songs) {
            resultSet.add(simfileSourceDtoToDomain(song.source))
            if (song.audioFromOtherSource != null) {
                resultSet.add(simfileSourceDtoToDomain(song.audioFromOtherSource))
            }
            val fromVideos = song.videoOverride?.sources?.mapNotNull{it.otherSimfile}
            if (fromVideos?.isEmpty() == false) {
                fromVideos.forEach {
                    resultSet.add(simfileSourceDtoToDomain(it))
                }
            }
        }
        return resultSet.toList()
    }

    fun getVideoSourcesToProduce(): Map<String,List<VideoSourceDto>> {
        val resultMap = mutableMapOf<String, List<VideoSourceDto>>()
        for (song in config.songs) {
            val videoSources = song.videoOverride?.sources.orEmpty()
            if (videoSources.isNotEmpty()) resultMap.put(song.id, videoSources)
        }
        return resultMap.toMap()
    }

    fun getVideoUrlsToDownload(videoSourcesToProduce: Map<String,List<VideoSourceDto>>)
        = videoSourcesToProduce.values.flatten().mapNotNull { it.url }.toSet()

    fun getAllSongDirectoryPairs() = config.songs.map{Pair(it.groups[config.defaultGroupDimension]!!,it.id)}

    private fun logAndError(message: String): Nothing {
        logger.error(message)
        error(message)
    }
}
