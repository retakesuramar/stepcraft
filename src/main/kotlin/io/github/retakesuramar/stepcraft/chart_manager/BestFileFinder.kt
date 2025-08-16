package io.github.retakesuramar.stepcraft.chart_manager

import io.github.retakesuramar.stepcraft.enums.ChartFormat
import io.github.retakesuramar.stepcraft.getLogger
import java.nio.file.Files
import java.nio.file.Path

object BestFileFinder {
    private val logger = getLogger(this)

    private fun getBestFile(songDirectory: Path, extensions: List<String>, itemDescription: String): Path? {
        if (extensions.isEmpty()) return null
        val firstExtension = extensions.first()
        val filesWithFirstExtension = Files.newDirectoryStream(songDirectory).use { dirStream ->
            dirStream.filter {
                it.fileName.toString().endsWith(".$firstExtension", ignoreCase = true)
            }
        }
        if (filesWithFirstExtension.isEmpty()) {
            return getBestFile(
                songDirectory = songDirectory,
                extensions = extensions.drop(1),
                itemDescription = itemDescription
            )
        } else if (filesWithFirstExtension.size > 1) {
            logger.error("More than one $itemDescription found for type $firstExtension")
            return null
        }
        return filesWithFirstExtension.first()
    }

    fun getBestChartFile(songDirectory: Path): Pair<Path, ChartFormat>? {
        val bestFile = getBestFile(
            songDirectory = songDirectory,
            extensions = listOf("ssc", "sm", "dwi"),
            itemDescription = "chart file"
        ) ?: return null
        val chartFormat = ChartFormat.values().firstOrNull {
            it.name == bestFile.fileName.toString().substringAfterLast(".").uppercase()
        } ?: return null
        return Pair(bestFile, chartFormat)
    }

    fun getBestMusicFile(songDirectory: Path): Path? {
        return getBestFile(
            songDirectory = songDirectory,
            extensions = listOf("ogg", "mp3"),
            itemDescription = "audio file"
        )
    }

    fun getBestVideoFile(songDirectory: Path): Path? {
        return getBestFile(
            songDirectory = songDirectory,
            extensions = listOf("mp4", "avi"),
            itemDescription = "video file"
        )
    }
}
