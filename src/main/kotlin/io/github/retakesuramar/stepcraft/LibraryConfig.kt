package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.json_model.*
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import java.nio.file.Files
import java.nio.file.Path

class LibraryConfig(
    configFilePath: String,
    baselineConfigFilePath: String?
) {
    private val logger = getLogger(this)

    private val config = parseJson(configFilePath)
    private val baselineConfig = baselineConfigFilePath?.let{parseJson(it)}
    private val zivMap = baselineConfig?.songs?.asSequence()
        ?.mapNotNull {
            if (it.source.sourceType == SimfileSourceType.ZIV) {
                Pair(it.source.zivId, it)
            } else null
        }?.toMap() ?: emptyMap()
    private val ddrukMap = baselineConfig?.songs?.asSequence()
        ?.mapNotNull {
            if (it.source.sourceType == SimfileSourceType.DDRUK) {
                Pair(it.source.ddrukPackName + "_" + it.source.ddrukSongName, it)
            } else null
        }?.toMap() ?: emptyMap()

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

    fun getSimfilesToDownload(): List<SimfileSource> {
        val resultSet = mutableSetOf<SimfileSource>()
        for (song in config.songs) {
            val existingSong = if (song.source.sourceType == SimfileSourceType.ZIV) {
                zivMap[song.source.zivId]
            } else {
                ddrukMap[song.source.ddrukPackName + "_" + song.source.ddrukSongName]
            }
            if (existingSong == null) {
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

    fun getVideoUrlsToDownload(): List<String> {
        val resultSet = mutableSetOf<String>()
        for (song in config.songs) {
            val existingSong = if (song.source.sourceType == SimfileSourceType.ZIV) {
                zivMap[song.source.zivId]
            } else {
                ddrukMap[song.source.ddrukPackName + "_" + song.source.ddrukSongName]
            }
            if (existingSong == null) {
                resultSet.addAll(song.videoOverride?.sources?.mapNotNull{it.url}.orEmpty())
                continue
            }
            for (source in song.videoOverride?.sources?.filter{it.url != null}.orEmpty()) {
                val existingSource = existingSong.videoOverride?.sources?.firstOrNull{it.url == source.url}
                if ((existingSource == null)
                    || (existingSource.speedMod != source.speedMod)
                    || (existingSource.cuts != source.cuts)
                    || (existingSource.makeSeamless != source.makeSeamless)) {
                    resultSet.add(source.url!!)
                }
            }
        }
        return resultSet.toList()
    }

    private fun logAndError(message: String): Nothing {
        logger.error(message)
        error(message)
    }
}
