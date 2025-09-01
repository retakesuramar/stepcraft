package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.readLines

object DwiToSmConverter {
    enum class DwiMetadataType {
        TITLE,
        ARTIST,
        BPM,
        DISPLAYBPM,
        GAP,
        SAMPLESTART,
        SAMPLELENGTH
    }

    enum class StepDirection { UP, DOWN, LEFT, RIGHT }

    data class DwiEighthBeat(
        val step: Set<StepDirection>,
        val hold: Set<StepDirection> = emptySet()
    )

    data class DwiMeasure(val beats: List<DwiEighthBeat>)

    enum class DwiDifficulty {
        BEGINNER,
        BASIC,
        ANOTHER,
        MANIAC
    }

    data class DwiChart(
        val isDouble: Boolean,
        val difficulty: DwiDifficulty,
        val rating: Int,
        val measures: List<DwiMeasure>
    )

    private val logger = getLogger(this)

    private fun addMetadataIfPresent(
        line: String,
        dwiMetadata: MutableMap<DwiMetadataType, String>
    ) = DwiMetadataType.entries.any {
        val prefix = "#$it:"
        if (line.startsWith(prefix)) {
            val metadataValue = line.substringAfter(prefix).let { mayEndInSemicolon ->
                if (mayEndInSemicolon.endsWith(";"))
                    mayEndInSemicolon.substringBeforeLast(";")
                else mayEndInSemicolon
            }
            dwiMetadata.put(it, metadataValue)
            true
        } else false
    }

    private fun expectedMeasureLength(measureCandidate: String): Int {
        var result = 0
        var notes = 0

        while (result < measureCandidate.length && notes < 8) {
            if (result + 2 < measureCandidate.length && measureCandidate[result + 1] == '!') {
                // 3-char note like "A!2" or "2!4"
                result += 3
            } else {
                // 1-char note like "A" or "7"
                result += 1
            }
            notes++
        }

        return if (notes < 8) {
            val numberOfBangs = measureCandidate.count {it == '!'}
            return 8 + (2 * numberOfBangs)
        } else result
    }

    // TODO: Support other formats of DWI where the measure contains parentheses
    private fun isValidMeasure(measure: String): Boolean {
        val validMeasureChars = (0..9).map{it.toString()} + "!AB".toCharArray().map{it.toString()}
            .minus("5")
        if (measure.any{!validMeasureChars.contains(it.toString())}) return false
        return (measure.length == expectedMeasureLength(measure))
    }

    private fun Char.toDwiEighthBeatSet() = when (this) {
        '1' -> setOf(StepDirection.DOWN, StepDirection.LEFT)
        '2' -> setOf(StepDirection.DOWN)
        '3' -> setOf(StepDirection.DOWN, StepDirection.RIGHT)
        '4' -> setOf(StepDirection.LEFT)
        '6' -> setOf(StepDirection.RIGHT)
        '7' -> setOf(StepDirection.UP, StepDirection.LEFT)
        '8' -> setOf(StepDirection.UP)
        '9' -> setOf(StepDirection.UP, StepDirection.RIGHT)
        '0' -> emptySet()
        'A' -> setOf(StepDirection.UP, StepDirection.DOWN)
        'B' -> setOf(StepDirection.LEFT, StepDirection.RIGHT)
        else -> null
    }

    private fun indexOfThirdColon(line: String): Int {
        var index = -1
        repeat (3) {
            index = line.indexOf(':', index+1)
            if (index == -1) return -1
        }
        return index
    }

    private fun splitMeasuresIfNecessary(dwiLines: List<String>): List<String> {
        val resultList = dwiLines.toMutableList()
        var counter = 0
        var insideChart = false
        while (counter < resultList.size) {
            if (!insideChart && !resultList[counter].startsWith("#SINGLE") && !resultList[counter].startsWith("#DOUBLE")) {
                counter++
                continue
            }
            if (insideChart) {
                if (resultList[counter].contains(";")) {
                    if (resultList[counter].substringBefore(";").isNotBlank()) {
                        val newLine = ";" + resultList[counter].substringAfter(";")
                        resultList.add(counter+1, newLine)
                        resultList[counter] = resultList[counter].substringBefore(";")
                    } else if (resultList[counter].substringAfter(";").isNotBlank()) {
                        val newLine = resultList[counter].substringAfter(";")
                        resultList.add(counter+1, newLine)
                        resultList[counter] = ";"
                    }
                    if (resultList[counter].trim() == ";") {
                        resultList[counter] = ";"
                        insideChart = false
                        counter++
                        continue
                    }
                }
                val correctMeasureLength = expectedMeasureLength(resultList[counter])
                if (resultList[counter].length > correctMeasureLength) {
                    val newLine = resultList[counter].substring(correctMeasureLength)
                    resultList.add(counter+1, newLine)
                    resultList[counter] = resultList[counter].take(correctMeasureLength)
                    counter++
                } else if (resultList[counter].length == correctMeasureLength) {
                    counter++
                } else { // length < correctMeasureLength
                    if (((counter+1) < resultList.size) && (!resultList[counter+1].startsWith(";"))) {
                        resultList[counter] = resultList[counter] + resultList[counter+1]
                        resultList.removeAt(counter+1)
                        // process counter line again, as it will now have a longer length
                    } else {
                        // DWI seems to sometimes omit trailing zeros on the last measure
                        val newLine = StringBuilder()
                        newLine.append(resultList[counter])
                        val numZerosToAdd = correctMeasureLength - resultList[counter].length
                        resultList[counter] = resultList[counter] + "0".repeat(numZerosToAdd)
                        counter++
                    }
                }
            } else {
                // Starting a new chart
                while (resultList[counter].count{it==':'} < 3) {
                    if (counter == resultList.size) break
                    resultList[counter] = resultList[counter] + resultList[counter+1]
                    resultList.removeAt(counter+1)
                }
                val indexOfThirdColon = indexOfThirdColon(resultList[counter])
                val newLine = resultList[counter].substring(indexOfThirdColon+1)
                if (newLine.isNotBlank()) {
                    resultList.add(counter + 1, newLine)
                    resultList[counter] = resultList[counter].substring(0, indexOfThirdColon+1)
                }
                insideChart = true
                counter++
            }
        }
        return resultList
    }

    private fun parseDwi(
        dwiLines: List<String>
    ): Pair<Map<DwiMetadataType, String>,List<DwiChart>>? {
        val dwiMetadata = mutableMapOf<DwiMetadataType, String>()
        val dwiCharts = mutableListOf<DwiChart>()
        val newDwiLines = splitMeasuresIfNecessary(dwiLines)

        var currentChart: DwiChart? = null
        val currentChartMeasures = mutableListOf<DwiMeasure>()
        for (line in newDwiLines) {
            if (currentChart != null) {
                if (line.trim() == ";") {
                    dwiCharts.add(currentChart.copy(measures = currentChartMeasures.toList()))
                    currentChart = null
                    currentChartMeasures.clear()
                } else if (!isValidMeasure(line)) {
                    logger.error("Invalid measure found: $line")
                    return null
                } else {
                    var cursor = 0
                    val eighthBeats = mutableListOf<DwiEighthBeat>()
                    while (cursor < line.length) {
                        if ((cursor+1 < line.length) && (line[cursor+1] == '!')) {
                            val beatString = line.substring(cursor, cursor+3)
                            val beat = DwiEighthBeat(
                                step = beatString[0].toDwiEighthBeatSet() ?: return null,
                                hold = beatString[2].toDwiEighthBeatSet() ?: return null
                            )
                            eighthBeats.add(beat)
                            cursor += 3
                        } else {
                            eighthBeats.add(DwiEighthBeat(
                                step = line[cursor].toDwiEighthBeatSet() ?: return null
                            ))
                            cursor++
                        }
                    }
                    currentChartMeasures.add(DwiMeasure(eighthBeats.toList()))
                }
            } else {
                val isMetadata = addMetadataIfPresent(line, dwiMetadata)
                if ((!isMetadata) && (line.startsWith("#SINGLE") || line.startsWith("#DOUBLE"))) {
                    val parts = line.split(":")
                    currentChart = DwiChart(
                        isDouble = "#DOUBLE" == parts[0],
                        difficulty = DwiDifficulty.entries.firstOrNull{it.name == parts[1]} ?: return logger.error("Unknown difficulty").let{null},
                        rating = parts[2].toIntOrNull() ?: return logger.error("Non-numeric rating").let{null},
                        measures = emptyList()
                    )
                    currentChartMeasures.clear()
                }
            }
        }
        return Pair(dwiMetadata.toMap(), dwiCharts.toList())
    }

    private fun findBannerAndBackgroundFilenames(songDirectory: Path): Pair<String?,String?>? {
        val pngFiles = Files.newDirectoryStream(songDirectory).use { dirStream ->
            dirStream.filter {
                it.fileName.toString().endsWith(".png", ignoreCase = true)
            }
        }.map{it.fileName.toString()}
        val bgFileNames = pngFiles.filter{it.endsWith("-bg.png")}
        if (bgFileNames.size > 1) {
            logger.error("More than one background found, such as ${bgFileNames[0]}")
            return null
        }
        val bgFileName = bgFileNames.firstOrNull()
        val bannerFileNames = pngFiles - bgFileNames

        var computedBannerFilename: String? = null
        if (bannerFileNames.size > 1) {
            // Try to find correct filename by reference to bg
            if (bgFileName != null) {
                val bannerFileNameFromBg = "${bgFileName.substringBeforeLast("-bg.png")}.png"
                if (bannerFileNames.contains(bannerFileNameFromBg)) {
                    computedBannerFilename = bannerFileNameFromBg
                }
            } else {
                // Try to find correct filename from any other file which may be a superset
                val longestBannerFileName = bannerFileNames.maxBy{it.length}
                if (longestBannerFileName.contains("-")) {
                    val bannerFileNameFromLongest = "${longestBannerFileName.substringBeforeLast("-")}.png"
                    if (bannerFileNames.contains(bannerFileNameFromLongest)) {
                        computedBannerFilename = bannerFileNameFromLongest
                    }
                }
            }
            if (computedBannerFilename == null) {
                logger.error("More than one banner found, such as ${bannerFileNames[0]}. Cannot continue with conversion")
                return null
            }
        }

        val bannerFileName = computedBannerFilename ?: bannerFileNames.firstOrNull()
        return Pair(bannerFileName,bgFileName)
    }

    private fun convertGapToOffset(gap: String): String {
        val absoluteGap = if (gap.startsWith("-")) gap.substringAfter("-") else gap
        val prefix = if (gap.startsWith("-")) "" else "-"

        val paddedInput = absoluteGap.padStart(4, '0')
        val integerPart = paddedInput.dropLast(3)
        val decimalPart = paddedInput.takeLast(3).padEnd(6, '0')
        return "$prefix$integerPart.$decimalPart"
    }

    private fun ensureSixDecimalPlaces(input: String): String {
        val withDot = if (input.contains(".")) input else "$input."
        val beforeDot = withDot.substringBefore(".")
        val afterDot = withDot.substringAfter(".").padEnd(6, '0')
        return "$beforeDot.$afterDot"
    }

    private fun addSmMetadata(
        smLines: MutableList<String>,
        dwiMetadata: Map<DwiMetadataType, String>,
        songDirectory: Path
    ): Boolean {
        val title = dwiMetadata[DwiMetadataType.TITLE] ?: return logger.error("Missing title").let{false}
        val musicFile = BestFileFinder.getBestMusicFile(songDirectory) ?: return logger.error("No music found").let{false}
        val artist = dwiMetadata[DwiMetadataType.ARTIST] ?: logger.error("Missing artist").let {"Missing Artist"}

        smLines.add("#TITLE:$title;")
        smLines.add("#SUBTITLE:;")
        smLines.add("#ARTIST:$artist;")
        smLines.add("""
            #TITLETRANSLIT:;
            #SUBTITLETRANSLIT:;
            #ARTISTTRANSLIT:;
            #GENRE:;
            #CREDIT:;
        """.trimIndent())
        val (bannerFilename, bgFilename) = findBannerAndBackgroundFilenames(songDirectory) ?: return false
        bannerFilename?.let {
            smLines.add("#BANNER:$it;")
        }
        bgFilename?.let {
            smLines.add("#BACKGROUND:$it;")
        }
        smLines.add("""
            #LYRICSPATH:;
            #CDTITLE:;
        """.trimIndent())
        smLines.add("#MUSIC:${musicFile.fileName};")
        dwiMetadata[DwiMetadataType.GAP]?.let {
            val offset = convertGapToOffset(it)
            smLines.add("#OFFSET:$offset;")
        }
        dwiMetadata[DwiMetadataType.SAMPLESTART]?.let {
            val converted = ensureSixDecimalPlaces(it)
            smLines.add("#SAMPLESTART:$converted;")
        }
        dwiMetadata[DwiMetadataType.SAMPLELENGTH]?.let {
            val converted = ensureSixDecimalPlaces(it)
            smLines.add("#SAMPLELENGTH:$converted;")
        }
        smLines.add("#SELECTABLE:YES;")
        dwiMetadata[DwiMetadataType.DISPLAYBPM]?.let {
            val converted = ensureSixDecimalPlaces(it)
            smLines.add("#DISPLAYBPM:$converted;")
        }
        dwiMetadata[DwiMetadataType.BPM]?.let {
            val converted = ensureSixDecimalPlaces(it)
            smLines.add("#BPMS:0.000000=$converted")
            smLines.add(";")
        }
        smLines.add("""
            #STOPS:
            ;
        """.trimIndent())
        BestFileFinder.getBestVideoFile(songDirectory)?.let {
            val filename = it.fileName.toString()
            smLines.add("#BGCHANGES:0.000=$filename=1.000=0=0=1==$filename===,")
            smLines.add("""
                99999.000=-nosongbg-=1.000=0=0=0=StretchNoLoop====,
                99999=-nosongbg-=1.000=0=0=0 // don't automatically add -songbackground-
                ;
            """.trimIndent())
        }
        smLines.add("""
            #KEYSOUNDS:;
            #ATTACKS:;
        """.trimIndent())
        return true
    }

    private fun addSmChart(
        smLines: MutableList<String>,
        dwiChart: DwiChart
    ) {
        smLines.add("#NOTES:")
        val tab = "     "
        val singleOrDouble = if (dwiChart.isDouble) "dance-double" else "dance-single"
        smLines.add("$tab$singleOrDouble:")
        smLines.add("$tab:") // Chart description
        val smDifficulty = when (dwiChart.difficulty) {
            DwiDifficulty.BEGINNER -> "Beginner"
            DwiDifficulty.BASIC -> "Easy"
            DwiDifficulty.ANOTHER -> "Medium"
            DwiDifficulty.MANIAC -> "Hard"
        }
        smLines.add("$tab$smDifficulty:")
        smLines.add("$tab${dwiChart.rating}:")
        smLines.add("$tab:") // Groove Radar

        val currentlyHolding = mutableSetOf<StepDirection>()
        for (dwiMeasure in dwiChart.measures) {
            val measureLines = mutableListOf<String>()
            for (beat in dwiMeasure.beats) {
                val beatLine = StringBuilder()
                val beatStepMinusHold = beat.step - beat.hold
                listOf(
                    StepDirection.LEFT,
                    StepDirection.DOWN,
                    StepDirection.UP,
                    StepDirection.RIGHT
                ).forEach { stepDirection ->
                    val action = when {
                        beatStepMinusHold.contains(stepDirection) && !currentlyHolding.contains(stepDirection) -> '1'
                        beatStepMinusHold.contains(stepDirection) && currentlyHolding.contains(stepDirection) -> '3'
                        beat.hold.contains(stepDirection) -> '2'
                        else -> '0'
                    }
                    if (action == '2') {
                        currentlyHolding.add(stepDirection)
                    } else if (action == '3') {
                        currentlyHolding.remove(stepDirection)
                    }
                    beatLine.append(action)
                }
                measureLines.add(beatLine.toString())
            }
            if (listOf(1,3,5,7).all{measureLines[it] == "0000"}) {
                listOf(7,5,3,1).forEach{measureLines.removeAt(it)}
            }
            smLines.addAll(measureLines)
            smLines.add(",")
        }
        smLines.removeLast()
        smLines.add(";")
        smLines.add("")
    }

    fun convertDwiToSm(dwiFile: Path): Path? {
        val dwiLines = dwiFile.readLines()
        val (dwiMetadata, dwiCharts) = parseDwi(dwiLines) ?: return null

        val smLines = mutableListOf<String>()
        val metadataResult = addSmMetadata(smLines, dwiMetadata, dwiFile.parent)
        if (!metadataResult) return null

        val chartConfigs = dwiCharts.map{Pair(it.isDouble, it.difficulty)}.toSet()
        if (chartConfigs.size != dwiCharts.size) {
            logger.error("Duplicate charts, don't know what to do with those")
            return null
        }
        val difficultyOrder = listOf(
            DwiDifficulty.BEGINNER,
            DwiDifficulty.BASIC,
            DwiDifficulty.ANOTHER,
            DwiDifficulty.MANIAC
        ).withIndex().associate{it.value to it.index}
        require(DwiDifficulty.entries.all{difficultyOrder.containsKey(it)})
        val orderedChartConfigs = chartConfigs.sortedWith(
            compareBy<Pair<Boolean, DwiDifficulty>>{(isDouble,_) -> isDouble}
                .thenBy{(_,difficulty) -> difficultyOrder[difficulty]}
        )
        orderedChartConfigs.forEach{ (isDouble,difficulty) ->
            val chart = dwiCharts.first{(it.isDouble == isDouble) && (it.difficulty == difficulty)}
            addSmChart(smLines, chart)
        }

        val dwiFileProperName = dwiFile.fileName.toString().dropLast(4) // ".dwi" / ".DWI"
        val smFile = dwiFile.parent.resolve("$dwiFileProperName.sm")
        Files.write(smFile, smLines.toList(), StandardOpenOption.CREATE)
        return smFile
    }
}
