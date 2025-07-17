package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.json_model.*
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path

class LibraryConfig(
    configFilePath: String,
    baselineConfigFilePath: String?
) {
    private val logger = getLogger(this)

    private val config = parseJson(configFilePath)
    private val baselineConfig = baselineConfigFilePath?.let{parseJson(it)}

    private fun parseJson(configFilePath: String): LibraryConfigDto {
        val rawLines = Files.readAllLines(Path.of(configFilePath))
        val linesWithoutComments = rawLines.filter {
            !it.contains("//")
                || !it.substringBefore("//").isBlank()
        }
        return Json.decodeFromString<LibraryConfigDto>(linesWithoutComments.joinToString("\n"))
    }

    private fun simfileSourceDtoToDomain(dto: SimfileSourceDto) = if (dto.sourceType == SimfileSourceType.ZIV) {
        SimfileSource.ZivSource(dto.zivId ?: logAndError("zivId must not be null"))
    } else {
        SimfileSource.DdrukSource(
            dto.ddrukPackName ?: logAndError("ddrukPackName must not be null"),
            dto.ddrukSongName ?: logAndError("ddrukSongName must not be null")
        )
    }

    private fun getBaselineSong(song: SongDto) = baselineConfig?.songs?.firstOrNull{it.id == song.id}

    fun getSimfilesToDownload(): List<SimfileSource> {
        val resultSet = mutableSetOf<SimfileSource>()
        for (song in config.songs) {
            val existingSong = getBaselineSong(song)
            if ((existingSong == null) || (existingSong.source != song.source)) {
                resultSet.add(simfileSourceDtoToDomain(song.source))
                continue
            }
            if ((song.audioFromOtherSource != null) && (existingSong.audioFromOtherSource != song.audioFromOtherSource)) {
                resultSet.add(simfileSourceDtoToDomain(song.audioFromOtherSource))
            }
            val fromVideos = song.videoOverride?.sources?.mapNotNull{it.otherSimfile}
            if ((fromVideos?.isEmpty() == false) && (existingSong.videoOverride != song.videoOverride)) {
                fromVideos.forEach {
                    resultSet.add(simfileSourceDtoToDomain(it))
                }
            }
        }
        return resultSet.toList()
    }

    fun getVideoSourcesToProduce(): Map<String,List<VideoSourceDto>> {
        val resultMap = mutableMapOf<String, MutableList<VideoSourceDto>>()
        for (song in config.songs) {
            val existingSong = getBaselineSong(song)
            if (existingSong == null) {
                val newSources = song.videoOverride?.sources.orEmpty()
                resultMap.getOrPut(song.id){mutableListOf()}.addAll(newSources)
                continue
            }
            for (source in song.videoOverride?.sources?.filter{it.url != null}.orEmpty()) {
                val existingSource = existingSong.videoOverride?.sources?.firstOrNull{it.url == source.url}
                if ((existingSource == null)
                    || (existingSource.speedMod != source.speedMod)
                    || (existingSource.cuts != source.cuts)
                    || (existingSource.makeSeamless != source.makeSeamless)) {
                    resultMap.getOrPut(song.id){mutableListOf()}.add(source)
                }
            }
        }
        return resultMap.mapValues { it.value.toList() }.toMap()
    }

    fun getVideoUrlsToDownload(videoSourcesToProduce: Map<String,List<VideoSourceDto>>)
        = videoSourcesToProduce.values.flatten().mapNotNull { it.url }.toSet()

    private fun logAndError(message: String): Nothing {
        logger.error(message)
        error(message)
    }
}
