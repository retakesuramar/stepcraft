package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SongManipulations
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readLines

class ChartManager {
    private val logger = getLogger(this)

    private fun findTerminatorIndex(
        chartLines: List<String>,
        startingIndex: Int,
        description: String,
        songId: String
    ): Int? {
        if (chartLines[startingIndex].endsWith(";")) return startingIndex

        for (index in startingIndex until chartLines.size) {
            val line = chartLines[index]
            if (line.contains(";")) {
                if (line.endsWith(";")) {
                    return index
                } else {
                    logger.error("Song $songId had a line containing ; but not ending with it: $index")
                    return null
                }
            }
        }

        logger.error("Could not find a terminating semicolon for $description in song $songId")
        return null
    }

    private fun removeExtendedLines(
        chartLines: MutableList<String>,
        startingIndex: Int,
        description: String,
        songId: String
    ): Boolean {
        val terminatorIndex = findTerminatorIndex(chartLines, startingIndex, description, songId) ?: return false
        if (terminatorIndex > startingIndex) {
            val numLinesToRemove = terminatorIndex - startingIndex
            repeat(numLinesToRemove) { chartLines.removeAt(startingIndex + 1) }
        }
        return true
    }

    private fun applySimpleTextOverride(
        chartLines: MutableList<String>,
        linePrefix: String,
        precedingLinePrefixes: List<String>,
        newLine: String,
        songId: String
    ): Boolean {
        val existingLineStartingIndex = (0 until chartLines.size).firstOrNull { chartLines[it].startsWith(linePrefix) }
        if (existingLineStartingIndex == null) {
            for (precedingLinePrefix in precedingLinePrefixes.reversed()) {
                val precedingLineStartingIndex = (0 until chartLines.size).firstOrNull { chartLines[it].startsWith(precedingLinePrefix) }
                if (precedingLineStartingIndex != null) {
                    val precedingLineTerminatorIndex = findTerminatorIndex(
                        chartLines = chartLines,
                        startingIndex = precedingLineStartingIndex,
                        description = precedingLinePrefix,
                        songId = songId
                    ) ?: return false
                    chartLines.add(precedingLineTerminatorIndex+1, newLine)
                    return true
                }
            }

            val firstNonBlankLine = (0 until chartLines.size).firstOrNull { chartLines[it].isNotBlank() }
            if (firstNonBlankLine == null) {
                chartLines.addFirst(newLine)
            } else {
                chartLines.add(firstNonBlankLine+1, newLine)
            }
        } else {
            if (!removeExtendedLines(
                chartLines,
                existingLineStartingIndex,
                linePrefix,
                songId
            )) return false
            chartLines[existingLineStartingIndex] = newLine
        }
        return true
    }

    private fun applyBgChangesOverride(
        chartLines: MutableList<String>,
        newLines: List<String>,
        songId: String
    ): Boolean {
        var insertionPoint: Int? = null
        val existingLineStartingIndex = (0 until chartLines.size).firstOrNull { chartLines[it].startsWith("#BGCHANGES") }
        if (existingLineStartingIndex == null) {
            val succeedingLinePrefixes = listOf("#KEYSOUNDS", "#ATTACKS", "#NOTES")
            for (succeedingLinePrefix in succeedingLinePrefixes) {
                val succeedingLineStartingIndex = (0 until chartLines.size).firstOrNull { chartLines[it].startsWith(succeedingLinePrefix) }
                if (succeedingLineStartingIndex != null) {
                    insertionPoint = succeedingLineStartingIndex
                    break
                }
            }
            // If none of the succeeding line prefixes are present, just insert on first non-blank line (this should never happen)
            if (insertionPoint == null) {
                insertionPoint = (0 until chartLines.size).firstOrNull { chartLines[it].isNotBlank() } ?: 0
            }
            // If we would have inserted just after a comment, insert before the comment
            if ((insertionPoint > 0) && chartLines[insertionPoint-1].startsWith("//")) {
                insertionPoint--
            }
            // If we would have inserted just after a blank line, insert before the blank line
            if ((insertionPoint > 0) && (chartLines[insertionPoint-1].isBlank())) {
                insertionPoint--
            }
        } else {
            if (!removeExtendedLines(
                    chartLines,
                    existingLineStartingIndex,
                    "#BGCHANGES",
                    songId
                )) return false
            chartLines.removeAt(existingLineStartingIndex)
            insertionPoint = existingLineStartingIndex
        }
        for (newLine in newLines.reversed()) {
            chartLines.add(insertionPoint, newLine)
        }
        return true
    }

    private fun findTitle(chartLines: List<String>): String {
        val startingIndex = chartLines.indexOfFirst { it.trim().startsWith("#TITLE:") }
        if (startingIndex == -1) return "" // should never happen with valid simfile
        val firstLineWithoutPrefix = chartLines[startingIndex].substringAfter("#TITLE:")
        if (firstLineWithoutPrefix.contains(";")) {
            return firstLineWithoutPrefix.substringBefore(";")
        } else {
            val titleStringBuilder = StringBuilder()
            titleStringBuilder.appendLine(firstLineWithoutPrefix)
            for (line in chartLines.drop(startingIndex+1)) {
                if (line.contains(";")) {
                    titleStringBuilder.appendLine(line.substringBefore(";"))
                    return titleStringBuilder.toString()
                } else {
                    titleStringBuilder.appendLine(line)
                }
            }
            return titleStringBuilder.toString() // should never happen with valid simfile
        }
    }

    fun applyManipulations(
        songId: String,
        songDirectory: Path,
        songManipulations: SongManipulations
    ): Boolean {
        val bestChart = BestFileFinder.getBestChartFile(songDirectory)
        if (bestChart == null) {
            logger.error("Cannot proceed, as $songId has missing or duplicate chart")
            return false
        }
        val (chartFile, _) = bestChart.let {
            val (chartFile, chartFormat) = it
            if (chartFormat == ChartFormat.DWI) {
                val newChartFile = DwiToSmConverter.convertDwiToSm(chartFile) ?: return false
                Pair(newChartFile, ChartFormat.SM)
            } else it
        }

        val chartLines = chartFile.readLines().toMutableList()
        val hadBomAtStart = chartLines[0].startsWith(BOM)
        // Remove the BOM for processing, as it messes up startsWith calls
        if (hadBomAtStart) chartLines[0] = chartLines[0].drop(1)

        if (songManipulations.titleOverride != null) {
            val title = songManipulations.titleOverride{findTitle(chartLines)}
            val titleLine = "#TITLE:$title;"
            val overrideResult = applySimpleTextOverride(
                chartLines = chartLines,
                linePrefix = "#TITLE",
                precedingLinePrefixes = listOf("#VERSION"),
                newLine = titleLine,
                songId = songId
            )
            if (!overrideResult) return false
        }

        if (songManipulations.artistOverride != null) {
            val artistLine = "#ARTIST:${songManipulations.artistOverride};"
            val overrideResult = applySimpleTextOverride(
                chartLines = chartLines,
                linePrefix = "#ARTIST",
                precedingLinePrefixes = listOf("#VERSION", "#TITLE"),
                newLine = artistLine,
                songId = songId
            )
            if (!overrideResult) return false
        }

        if (songManipulations.genreOverride != null) {
            val genreLine = "#GENRE:${songManipulations.genreOverride};"
            val overrideResult = applySimpleTextOverride(
                chartLines = chartLines,
                linePrefix = "#GENRE",
                precedingLinePrefixes = listOf("#VERSION", "#TITLE", "#ARTIST"),
                newLine = genreLine,
                songId = songId
            )
            if (!overrideResult) return false
        }

        if (songManipulations.audioFromOtherSource != null) {
            val newAudioFilename = songManipulations.audioFromOtherSource.fileName.toString()
            val newAudioFile = songDirectory.resolve(newAudioFilename)
            if (Files.exists(newAudioFile)) {
                Files.delete(newAudioFile)
            }
            Files.copy(songManipulations.audioFromOtherSource, newAudioFile)
            val musicLine = "#MUSIC:$newAudioFilename;"
            val overrideResult = applySimpleTextOverride(
                chartLines = chartLines,
                linePrefix = "#MUSIC",
                precedingLinePrefixes = listOf("#VERSION", "#TITLE", "#ARTIST", "#GENRE"),
                newLine = musicLine,
                songId = songId
            )
            if (!overrideResult) return false
        }

        if (songManipulations.videoOverride != null) {
            val newVideoFilename = songManipulations.videoOverride.videoFromOtherSource.fileName.toString()
            val newVideoFile = songDirectory.resolve(newVideoFilename)
            if (Files.exists(newVideoFile)) {
                Files.delete(newVideoFile)
            }
            Files.copy(songManipulations.videoOverride.videoFromOtherSource, newVideoFile)

            val chartOffsetStr = String.format("%.3f", songManipulations.videoOverride.chartOffset)
            val speedModStr = String.format("%.3f", songManipulations.videoOverride.overallSpeedMod)
            val fiveToSeven = when {
                songManipulations.videoOverride.loop && songManipulations.videoOverride.stretch -> "1=0=StretchRewind" // StretchRewind
                songManipulations.videoOverride.loop && !songManipulations.videoOverride.stretch -> "0=0=" // Not StretchNoLoop or StretchRewind; will still loop
                songManipulations.videoOverride.stretch -> "0=1=StretchNoLoop" // StretchNoLoop
                else -> return logger.error("Song $songId: stretch and loop can't both be false").let{false}
            }
            val bgChangesLines = listOf(
                "#BGCHANGES:$chartOffsetStr=$newVideoFilename=$speedModStr=0=$fiveToSeven====,",
                "99999=-nosongbg-=1.000=0=0=0 // don't automatically add -songbackground-",
                ";"
            )
            val overrideResult = applyBgChangesOverride(
                chartLines,
                bgChangesLines,
                songId
            )
            if (!overrideResult) return false
        }

        // Re-add the BOM if it was removed earlier
        if (hadBomAtStart) chartLines[0] = BOM + chartLines[0]

        Files.delete(chartFile)
        Files.write(chartFile, chartLines.toList())

        return true
    }

    companion object {
        private const val BOM = '\uFEFF'
    }
}
