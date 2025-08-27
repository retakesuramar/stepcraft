package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.klogging.NoCoLogger
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.coroutines.future.asDeferred
import java.nio.file.Path

class DownloadManager(
    private val stepCraftDirectory: StepCraftDirectory,
    private val simfilesToDownload: List<SimfileSource>,
    private val videoUrlsToDownload: Set<String>,
    private val ytDlpPath: String
) {
    private val logger = getLogger(this)

    private fun getUrl(simfileSource: SimfileSource) = when (simfileSource) {
        is SimfileSource.ZivSource -> "https://zenius-i-vanisher.com/v5.2/download.php?type=ddrsimfile&simfileid=${simfileSource.zivId}"
        is SimfileSource.DdrukSource -> run {
            val escapedPackName = simfileSource.packName
                .replace(" ", "%20")
                .replace("(", "%28")
                .replace(")", "%29")
            "https://web.archive.org/web/20191101204247if_/http://makou.pestermom.com:80/ddruk/$escapedPackName.zip"
        }
    }

    private fun getYtDlpCommand(
        url: String,
        destFile: Path,
        host: String
    ): List<String> {
        val command = mutableListOf<String>()
        command.add(ytDlpPath)
        if (host != "wbm") {
            command.addAll(listOf("-f", "bv[height<=600]"))
        }
        command.addAll(listOf(
            "-o", destFile.toString(),
            url
        ))
        return command.toList()
    }

    suspend fun downloadAll() {
        val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).build()
        var simfilesToGo = simfilesToDownload.size
        if (simfilesToGo > 0) {
            logger.info("About to download or cache-verify $simfilesToGo simfile(s)")
        }
        simfilesToDownload.forEach { source ->
            val destFile = stepCraftDirectory.getCacheFileIfNotExists(getZipFilename(source)) ?: run {
                simfilesToGo--
                logger.info("Cache-verified a simfile, $simfilesToGo to go")
                return@forEach
            }
            logger.info("About to download a simfile (it was not in the cache)")
            val url = getUrl(source)
            val request = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .GET()
                .build()
            val responseFuture = client.sendAsync(request, HttpResponse.BodyHandlers.ofFile(destFile))
            // TODO: Parallel downloads with Semaphore to limit concurrency
            responseFuture.asDeferred().await()
            simfilesToGo--
            logger.info("Downloaded a simfile, $simfilesToGo to go")
        }

        var videosToGo = videoUrlsToDownload.size
        if (videosToGo > 0) {
            logger.info("About to download or cache-verify $videosToGo video(s)")
        }
        videoUrlsToDownload.forEach { url ->
            val (filename, host) = getFilenameAndHostFromVideoUrl(url, logger) ?: run {
                videosToGo--
                logger.error("Unexpected video URL $url")
                return@forEach
            }
            val destFile = stepCraftDirectory.getCacheFileIfNotExists(filename) ?: run {
                videosToGo--
                logger.info("Cache-verified a video, $videosToGo to go")
                return@forEach
            }
            val downloadLogFile = stepCraftDirectory.getVideoDownloadLogFile(filename)
            val command = getYtDlpCommand(
                url = url,
                destFile = destFile,
                host = host
            )
            logger.info("About to download a video (it was not in the cache); command to run is: ${commandToLoggableString(command)}")
            val process = ProcessBuilder(command).redirectOutput(downloadLogFile.toFile())
                .redirectErrorStream(true)
                .start()
            val exitValue = process.onExit().asDeferred().await().exitValue()
            videosToGo--
            if (exitValue != 0) {
                logger.error("Failure to download $url - see the log file in ~/.stepcraft/download-logs")
                return@forEach
            }
            logger.info("Downloaded a video, $videosToGo to go")
        }
    }

    companion object {
        val VIDEO_ID_REGEXES = mapOf(
            "yt" to listOf(
                Regex("""^https://m\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$"""),
                Regex("""^https://youtu\.be/([A-Za-z0-9_-]+)$"""),
                Regex("""^https://www\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$""")
            ),
            "wbm" to listOf(
                Regex("""^http://web\.archive\.org/web/[0-9]{14}/https://www\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$"""),
                Regex("""^https://web\.archive\.org/web/[0-9]{14}/https://www\.youtube\.com/watch\?v=([A-Za-z0-9_-]+)$""")
            )
        )

        fun getZipFilename(simfileSource: SimfileSource) = when (simfileSource) {
            is SimfileSource.ZivSource -> "ziv-${simfileSource.zivId}.zip"
            is SimfileSource.DdrukSource -> "ddruk-${simfileSource.packName.replace(" ","")}.zip"
        }

        fun getFilenameAndHostFromVideoUrl(videoUrl: String, logger: NoCoLogger): Pair<String,String>? {
            for ((host,regexes) in VIDEO_ID_REGEXES) {
                for (regex in regexes) {
                    val match = regex.find(videoUrl)
                    if (match != null) {
                        return Pair("$host-${match.groupValues[1]}.mp4", host)
                    }
                }
            }
            logger.error("URL did not match any known host: $videoUrl")
            return null
        }

        fun getFilenameFromVideoUrl(videoUrl: String, logger: NoCoLogger): String? {
            val (filename, _) = getFilenameAndHostFromVideoUrl(videoUrl, logger) ?: return null
            return filename
        }
    }
}
