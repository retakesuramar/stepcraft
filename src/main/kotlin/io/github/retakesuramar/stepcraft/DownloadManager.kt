package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.klogging.NoCoLogger
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.coroutines.future.asDeferred

class DownloadManager(
    private val stepCraftDirectory: StepCraftDirectory,
    private val simfilesToDownload: List<SimfileSource>,
    private val videoUrlsToDownload: Set<String>,
) {
    private val logger = getLogger(this)

    private fun getUrl(simfileSource: SimfileSource) = when (simfileSource) {
        is SimfileSource.ZivSource -> "https://zenius-i-vanisher.com/v5.2/download.php?type=ddrsimfile&simfileid=${simfileSource.zivId}"
        is SimfileSource.DdrukSource -> TODO()
    }

    suspend fun downloadAll() {
        val client = HttpClient.newBuilder().build()
        logger.info("About to download ${simfilesToDownload.size} simfiles")
        var simfilesDownloaded = 0
        for (source in simfilesToDownload) {
            val destFile = stepCraftDirectory.getCacheFileIfNotExists(getSimfileFilename(source)) ?: continue
            val url = getUrl(source)
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .build()
            val responseFuture = client.sendAsync(request, HttpResponse.BodyHandlers.ofFile(destFile))
            // TODO: Parallel downloads with Semaphore to limit concurrency
            responseFuture.asDeferred().await()
            simfilesDownloaded++
            logger.info("Downloaded $simfilesToDownload simfiles, ${simfilesToDownload.size - simfilesDownloaded} to go")
        }

        logger.info ("About to download ${videoUrlsToDownload.size} videos")
        var videosDownloaded = 0
        for (url in videoUrlsToDownload) {
            val filename = getFilenameFromVideoUrl(url, logger)
            if (filename == null) {
                logger.error("Unexpected video URL $url")
                continue
            }
            val destFile = stepCraftDirectory.getCacheFileIfNotExists(filename) ?: continue
            val downloadLogFile = stepCraftDirectory.getVideoDownloadLogFile(filename)
            val command = """
                yt-dlp -f "bv[height<=600]" -o $destFile "$url" > $downloadLogFile
            """.trimIndent()
            val process = ProcessBuilder(command).start()
            val exitValue = process.onExit().asDeferred().await().exitValue()
            if (exitValue != 0) {
                logger.error("Failure to download $url - see the log file in ~/.stepcraft/download-logs")
            }
            videosDownloaded++
            logger.info("Downloaded $videosDownloaded videos, ${videoUrlsToDownload.size - videosDownloaded} to go")
        }
    }

    companion object {
        val VIDEO_ID_REGEXES = mapOf(
            "yt" to listOf(
                Regex("""https://m\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$"""),
                Regex("""https://youtu\.be/([A-Za-z0-9_-]+)$"""),
                Regex("""https://www\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$""")
            )
        )

        fun getSimfileFilename(simfileSource: SimfileSource) = when (simfileSource) {
            is SimfileSource.ZivSource -> "${simfileSource.zivId}.zip"
            is SimfileSource.DdrukSource -> TODO()
        }

        fun getFilenameFromVideoUrl(videoUrl: String, logger: NoCoLogger): String? {
            for ((host,regexes) in VIDEO_ID_REGEXES) {
                for (regex in regexes) {
                    val match = regex.find(videoUrl)
                    if (match != null) {
                        return "$host-${match.groupValues[1]}.mp4"
                    }
                }
            }
            logger.error("URL did not match any known host: $videoUrl")
            return null
        }
    }
}
