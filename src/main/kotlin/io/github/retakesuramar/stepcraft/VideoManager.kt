package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.json_model.VideoSourceDto
import java.nio.file.Files
import java.nio.file.Path

class VideoManager(
    private val stepCraftDirectory: StepCraftDirectory,
    private val externalDirectoryManager: ExternalDirectoryManager,
    private val videoSourcesToProduce: Map<String,List<VideoSourceDto>>
) {
    private val logger = getLogger(this)

    private fun getSourcePath(videoSourceDto: VideoSourceDto) = when (videoSourceDto.sourceType) {
        VideoSourceType.HOSTED_VIDEO -> videoSourceDto.url
            ?.let{ DownloadManager.getFilenameFromVideoUrl(it) }
            ?.let{ stepCraftDirectory.getCacheFileIfExists(it) }
        VideoSourceType.STOCK -> externalDirectoryManager.getStockVideo(videoSourceDto)
        VideoSourceType.OTHER_SIMFILE -> TODO("Needs to parse metadata to achieve this")
    }

    private fun concatLosslessNoSpaces(inputs: List<Path>, output: Path) {
        val process = ProcessBuilder(
            "ffmpeg",
            "-f", "concat",
            "-safe", "0",
            "-protocol_whitelist", "file,pipe,fd,crypto,data",
            "-i", "-",
            "-c", "copy",
            "-movflags", "+faststart",
            output.toString()
        ).redirectErrorStream(true)
            .start()

        process.outputStream.bufferedWriter().use { writer ->
            for (input in inputs) {
                val sanitizedInput = input.toString().replace("\\", "\\\\")
                writer.write("file ${sanitizedInput}\n")
            }
        }

        process.inputStream.bufferedReader().use { it.forEachLine { /* consume logs */ } }

        process.waitFor()
    }

    fun produceVideos() {
        sources@for ((id,sourceList) in videoSourcesToProduce) {
            if (sourceList.size > 1) {
                logger.error("Song $id: Support for concatenating multiple videos is not yet implemented, only the first video will be read")
            }
            val videoSource = sourceList.first()
            val sourcePath = getSourcePath(videoSource)
            if (sourcePath == null) {
                logger.error("Song $id: Could not find video path")
                continue
            }
            val destVideoParts = mutableListOf<Path>()
            for ((index,cut) in videoSource.cuts.orEmpty().withIndex()) {
                if ((cut.size != 2) || (cut[0] > cut[1])) {
                    logger.error("Song $id: A cut must have exactly two ascending values")
                    continue@sources
                }

                val destFilename = "${id}_$index.mp4"
                val destPath = stepCraftDirectory.getVideoOutputFile(destFilename)
                destVideoParts.add(destPath)

                // ffmpeg -i input.mp4 -ss 74.123 -to 84.456 -c:v libx264 -an output.mp4
                ProcessBuilder(
                    "ffmpeg",
                    "-i", sourcePath.toString(),
                    "-ss", cut[0].toString(),
                    "-to", cut[1].toString(),
                    "-c:v", "libx264",
                    "-an",
                    destPath.toString()
                ).redirectErrorStream(true)
                    .start()
                    .waitFor()
                if (!Files.exists(destPath)) {
                    logger.error("Song $id: Failed to cut part $index")
                    continue@sources
                }
            }
            val concatenatedDestFilename = if (videoSource.makeSeamless) {
                "${id}_notseamless.mp4"
            } else {
                "$id.mp4"
            }
            val concatenatedDestPath = stepCraftDirectory.getVideoOutputFile(concatenatedDestFilename)
            if (videoSource.cuts.isNullOrEmpty()) {
                Files.copy(sourcePath, concatenatedDestPath)
            } else {
                concatLosslessNoSpaces(destVideoParts.toList(), concatenatedDestPath)
            }
            if (!Files.exists(concatenatedDestPath)) {
                logger.error("Failed to create concatenated video for song $id")
                continue@sources
            }
            if (videoSource.makeSeamless) {
                val finalDestFilename = "$id.mp4"
                val finalDestPath = stepCraftDirectory.getVideoOutputFile(finalDestFilename)
                // ffmpeg.exe -i source.mp4 -filter_complex [0:v]split[f][r];[f]setpts=N/FRAME_RATE/TB[fwd];[r]reverse,trim=start_frame=1,setpts=N/FRAME_RATE/TB[rev];[fwd][rev]concat=n=2:v=1:a=0[v] -map [v] -c:v libx264 -crf 18 -preset medium -pix_fmt yuv420p -movflags +faststart dest.mp4
                ProcessBuilder(
                    "ffmpeg",
                    "-i", concatenatedDestPath.toString(),
                    "-filter_complex",
                    "[0:v]split[f][r];[f]setpts=N/FRAME_RATE/TB[fwd];[r]reverse,trim=start_frame=1,setpts=N/FRAME_RATE/TB[rev];[fwd][rev]concat=n=2:v=1:a=0[v]",
                    "-map", "[v]",
                    "-c:v", "libx264",
                    "-crf", "18",
                    "-preset", "medium",
                    "-pix_fmt", "yuv420p",
                    "-movflags", "+faststart",
                    finalDestPath.toString()
                ).redirectErrorStream(true)
                    .start()
                    .waitFor()
                if (!Files.exists(finalDestPath)) {
                    logger.error("Failed to create seamless video for song $id")
                    continue@sources
                }
            }
        }

        // TODO: refactor to use domain objects to avoid so many null checks
        // (a domain object is a sealed class, such as VideoSource which could be a HostedVideoSource or StockVideoSource etc)
    }
}
