package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.Cut
import io.github.retakesuramar.stepcraft.domain_model.VideoSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.collections.orEmpty

class VideoManager(
    private val stepCraftDirectory: StepCraftDirectory,
    private val externalDirectoryManager: ExternalDirectoryManager,
    private val videoSourcesToProduce: Map<String,List<VideoSource>>,
    private val ffmpegPath: String
) {
    private val logger = getLogger(this)

    private fun getSourcePath(videoSource: VideoSource) = when (videoSource.origin) {
        is VideoSourceOrigin.HostedVideoSource -> DownloadManager.getFilenameFromVideoUrl(videoSource.origin.url, logger)
            ?.let{ stepCraftDirectory.getCacheFileIfExists(it) }
        is VideoSourceOrigin.StockVideoSource -> externalDirectoryManager.getStockVideo(videoSource.origin)
        is VideoSourceOrigin.SimfileVideoSource -> stepCraftDirectory.getStockroomVideo(videoSource.origin.simfileSource)
    }

    private fun concatLosslessNoSpaces(inputs: List<Path>, output: Path) {
        val command = listOf(
            ffmpegPath,
            "-f", "concat",
            "-safe", "0",
            "-protocol_whitelist", "file,pipe,fd,crypto,data",
            "-i", "-",
            "-c", "copy",
            "-movflags", "+faststart",
            output.toString()
        )
        logger.info("About to run command: ${commandToLoggableString(command)}")
        val process = ProcessBuilder(command).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()

        process.outputStream.bufferedWriter().use { writer ->
            for (input in inputs) {
                val sanitizedInput = input.toString().replace("\\", "\\\\")
                writer.write("file ${sanitizedInput}\n")
            }
        }

        process.waitFor()
    }

    private fun getKeptPartsExcludingEnd(cuts: List<Cut>): List<Pair<Double, Double>> {
        if (cuts.isEmpty()) return emptyList()
        val resultList = cuts.zipWithNext { a, b -> a.cutEnd to b.cutStart }.toMutableList()
        if (cuts.first().cutStart > 0.0) {
            resultList.addFirst(Pair(0.0, cuts.first().cutStart))
        }
        return resultList.toList()
    }

    private fun splitSinglePartFromVideo(
        source: Path,
        dest: Path,
        start: Double,
        end: Double?
    ) {
        val command = mutableListOf(
            ffmpegPath,
            "-i", source.toString(),
            "-ss", start.toString()
        )
        if (end != null) {
            command.addAll(listOf(
                "-to", end.toString()
            ))
        }
        command.addAll(listOf(
            "-c:v", "libx264",
            "-an",
            dest.toString()
        ))

        logger.info("About to run command: ${commandToLoggableString(command)}")

        ProcessBuilder(command).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor()
    }

    private fun splitVideo(
        cuts: List<Cut>?,
        songId: String,
        source: Path,
        includeEndOfVideo: Boolean
    ): List<Path>? {
        val destVideoParts = mutableListOf<Path>()
        val keptPartsExcludingEnd = getKeptPartsExcludingEnd(cuts.orEmpty())
        for ((index, keptPart) in keptPartsExcludingEnd.withIndex()) {
            val fileIndex = index+1
            val destFilename = "${songId}_$fileIndex.mp4"
            val dest = stepCraftDirectory.getVideoOutputFile(destFilename)
            destVideoParts.add(dest)

            // ffmpeg -i input.mp4 -ss 74.123 -to 84.456 -c:v libx264 -an output.mp4
            val (keptStart, keptEnd) = keptPart
            splitSinglePartFromVideo(
                source,
                dest,
                keptStart,
                keptEnd
            )
            if (!Files.exists(dest)) {
                logger.error("Song $songId: Failed to cut part $fileIndex")
                return null
            }
        }
        if (includeEndOfVideo && !cuts.isNullOrEmpty()) {
            val lastPartStart = cuts.last().cutEnd
            val lastPartIndex = destVideoParts.size + 1
            val destFilename = "${songId}_$lastPartIndex.mp4"
            val dest = stepCraftDirectory.getVideoOutputFile(destFilename)
            destVideoParts.add(dest)

            // ffmpeg -i input.mp4 -ss 74.123 -c:v libx264 -an output.mp4
            splitSinglePartFromVideo(
                source,
                dest,
                lastPartStart,
                null
            )
            if (!Files.exists(dest)) {
                logger.error("Song $songId: Failed to cut part $lastPartIndex")
                return null
            }
        }

        return destVideoParts.toList()
    }

    private fun makeSeamless(
        source: Path,
        dest: Path
    ) {
        // ffmpeg.exe -i source.mp4 -filter_complex [0:v]split[f][r];[f]setpts=N/FRAME_RATE/TB[fwd];[r]reverse,trim=start_frame=1,setpts=N/FRAME_RATE/TB[rev];[fwd][rev]concat=n=2:v=1:a=0[v] -map [v] -c:v libx264 -crf 18 -preset medium -pix_fmt yuv420p -movflags +faststart dest.mp4
        val command = listOf(
            ffmpegPath,
            "-i", source.toString(),
            "-filter_complex",
            "[0:v]split[f][r];[f]setpts=N/FRAME_RATE/TB[fwd];[r]reverse,trim=start_frame=1,setpts=N/FRAME_RATE/TB[rev];[fwd][rev]concat=n=2:v=1:a=0[v]",
            "-map", "[v]",
            "-c:v", "libx264",
            "-crf", "18",
            "-preset", "medium",
            "-pix_fmt", "yuv420p",
            "-movflags", "+faststart",
            dest.toString()
        )
        logger.info("About to run command: ${commandToLoggableString(command)}")
        ProcessBuilder(command).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor()
    }

    private fun remux(
        source: Path,
        dest: Path
    ) {
        // ffmpeg -i in.mp4 -c:v libx264 -an -movflags +faststart out.mp4
        val command = listOf(
            ffmpegPath,
            "-i", source.toString(),
            "-c:v", "libx264",
            "-an",
            "-movflags", "+faststart",
            dest.toString()
        )
        logger.info("About to run command: ${commandToLoggableString(command)}")
        ProcessBuilder(command).redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.DISCARD)
            .start()
            .waitFor()
    }

    fun processIdenticalVideos(
        songId: String,
        producedVideo: Path
    ): Set<String> {
        val newlyProduced = mutableSetOf<String>()
        for ((otherSongId,otherSourceList) in videoSourcesToProduce) {
            if ((songId != otherSongId) && (videoSourcesToProduce[songId] == otherSourceList)) {
                val otherDestFilename = "$otherSongId.mp4"
                val otherDestPath = stepCraftDirectory.getVideoOutputFile(otherDestFilename)
                Files.copy(producedVideo, otherDestPath)
                newlyProduced.add(otherSongId)
            }
        }
        return newlyProduced.toSet()
    }

    fun produceVideos() {
        val alreadyProduced = mutableSetOf<String>()
        sources@for ((songId,sourceList) in videoSourcesToProduce) {
            if (alreadyProduced.contains(songId)) continue@sources
            if (sourceList.size > 1) {
                logger.error("Song $songId: Support for concatenating multiple videos is not yet implemented, only the first video will be read")
            }
            val videoSource = sourceList.first()
            val sourcePath = getSourcePath(videoSource)
            if (sourcePath == null) {
                logger.error("Song $songId: Could not find video path")
                continue
            }
            if (videoSource.cuts.isNullOrEmpty() && !videoSource.makeSeamless && (videoSource.origin !is VideoSourceOrigin.HostedVideoSource)) {
                val sourcePathFilename = sourcePath.fileName.toString()
                val destPathFilename = when {
                    sourcePathFilename.lowercase().endsWith(".avi") -> "$songId.avi"
                    else -> "$songId.mp4"
                }
                val destPath = stepCraftDirectory.getVideoOutputFile(destPathFilename)
                Files.copy(sourcePath, destPath)
                continue
            } else if (videoSource.cuts.isNullOrEmpty() && !videoSource.makeSeamless) {
                // remux
                val destPathFilename = "$songId.mp4"
                val destPath = stepCraftDirectory.getVideoOutputFile(destPathFilename)
                remux(sourcePath, destPath)
                alreadyProduced.addAll(processIdenticalVideos(
                    songId = songId,
                    producedVideo = destPath
                ))
                continue
            }

            val destVideoParts = splitVideo(
                cuts = videoSource.cuts,
                songId = songId,
                source = sourcePath,
                includeEndOfVideo = videoSource.includeEndOfVideo
            ) ?: continue@sources
            val concatenatedDestFilenameExtension = if (videoSource.cuts.isNullOrEmpty()) {
                sourcePath.fileName.toString().substringAfterLast(".")
            } else {
                "mp4"
            }
            val concatenatedDestFilename = if (videoSource.makeSeamless) {
                "${songId}_notseamless.$concatenatedDestFilenameExtension"
            } else {
                "$songId.$concatenatedDestFilenameExtension"
            }
            val concatenatedDestPath = stepCraftDirectory.getVideoOutputFile(concatenatedDestFilename)
            if (videoSource.cuts.isNullOrEmpty()) {
                Files.copy(sourcePath, concatenatedDestPath)
            } else if (destVideoParts.size == 1) {
                Files.copy(destVideoParts.single(), concatenatedDestPath)
            } else {
                concatLosslessNoSpaces(destVideoParts.toList(), concatenatedDestPath)
            }
            if (!Files.exists(concatenatedDestPath)) {
                logger.error("Failed to create concatenated video for song $songId")
                continue@sources
            }

            val finalDestFilename = "$songId.mp4"
            val finalDestPath = stepCraftDirectory.getVideoOutputFile(finalDestFilename)
            if (videoSource.makeSeamless) {
                makeSeamless(
                    source = concatenatedDestPath,
                    dest = finalDestPath
                )
                if (!Files.exists(finalDestPath)) {
                    logger.error("Failed to create seamless video for song $songId")
                    continue@sources
                }
            }

            alreadyProduced.addAll(processIdenticalVideos(
                songId = songId,
                producedVideo = finalDestPath
            ))
        }
    }

    fun createIntroVideo(
        songDirectory: Path,
        introVideoDirectory: Path,
        offset: Double
    ) {
        val audioSource = BestFileFinder.getBestMusicFile(songDirectory) ?: return
        val videoSource = BestFileFinder.getBestVideoFile(songDirectory) ?: return

        Files.createDirectory(introVideoDirectory)
        val oldVideoFilename = videoSource.fileName.toString()
        val newVideoFilename = oldVideoFilename.substringBeforeLast(".") + " Video." + oldVideoFilename.substringAfterLast(".")
        val newVideoFile = introVideoDirectory.resolve(newVideoFilename)
        Files.copy(videoSource, newVideoFile)

        val oldAudioFilename = audioSource.fileName.toString()
        val newAudioFilenameWithoutLoop = oldAudioFilename.substringBeforeLast(".") + " Audio." + oldVideoFilename.substringAfterLast(".")
        val newAudioFilename = newAudioFilenameWithoutLoop.substringBeforeLast(".") + " (loop)." + oldAudioFilename.substringAfterLast(".")
        val newAudioFile = introVideoDirectory.resolve(newAudioFilename)
        if (offset == 0.0) {
            Files.copy(audioSource, newAudioFile)
        } else {
            val codec: String
            val qualitySwitch: String
            val qualityValue: String
            if (oldAudioFilename.lowercase().endsWith(".ogg")) {
                codec = "libvorbis"
                qualitySwitch = "-q:a"
                qualityValue = "5"
            } else if (oldAudioFilename.lowercase().endsWith(".mp3")) {
                codec = "libmp3lame"
                qualitySwitch = "-b:a"
                qualityValue = "192k"
            } else {
                logger.error("Unsupported format: $oldAudioFilename")
                return
            }

            //  - ffmpeg -ss 5 -i input.ogg -acodec libvorbis -q:a 5 output.ogg
            //  - ffmpeg -ss 5 -i input.mp3 -acodec libmp3lame -b:a 192k output.mp3
            val command = listOf(
                ffmpegPath,
                "-ss", offset.toString(),
                "-i", audioSource.toString(),
                "-acodec", codec,
                qualitySwitch, qualityValue,
                newAudioFile.toString()
            )
            logger.info("About to run command: ${commandToLoggableString(command)}")
            ProcessBuilder(command).redirectErrorStream(true)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .start()
                .waitFor()
            if (!Files.exists(newVideoFile)) {
                logger.error("Failed to trim audio file for intro video")
                return
            }
        }

        val audioFilenameWithoutExtension = newAudioFilenameWithoutLoop.substringBeforeLast(".")
        val videoFilenameWithoutExtension = newVideoFilename.substringBeforeLast(".")
        val luaLines = """
            return Def.ActorFrame {
                LoadActor( "$videoFilenameWithoutExtension" )..{
                    InitCommand=cmd(FullScreen);
                };
                LoadActor( "$audioFilenameWithoutExtension" )..{
                    OnCommand=cmd(play);
                };
            }
        """.trimIndent().split("\n")
        val luaFile = introVideoDirectory.resolve("default.lua")
        Files.write(luaFile, luaLines, StandardOpenOption.CREATE)
    }
}
