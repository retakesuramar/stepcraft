package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.klogging.NoCoLogger
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import kotlinx.coroutines.future.asDeferred
import java.nio.file.Path
import java.util.concurrent.CompletableFuture
import kotlin.jvm.optionals.getOrNull

class DownloadManager(
    private val stepCraftDirectory: StepCraftDirectory,
    private val simfilesToDownload: List<SimfileSource>,
    private val videoUrlsToDownload: Set<String>,
    private val ytDlpPath: String
) {
    private val logger = getLogger(this)

    private fun getUrl(simfileSource: SimfileSource) = when (simfileSource) {
        is SimfileSource.ZivSource -> "https://zenius-i-vanisher.com/v5.2/download.php?type=ddrsimfile&simfileid=${simfileSource.zivId}"
        is SimfileSource.ZivCustomSource -> "https://zenius-i-vanisher.com/v5.2/download.php?type=ddrsimfilecustom&simfileid=${simfileSource.zivId}"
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

    /**
     * ZIV custom ZIPs need special handling, as ZIV returns relative redirects, which are not supported by standard HTTP
     */
    private suspend fun <T> downloadZivCustomZip(
        zivCustomUrl: String,
        responseBodyHandler: HttpResponse.BodyHandler<T>
    ): CompletableFuture<HttpResponse<T>>? {
        var currentUri = URI.create(zivCustomUrl)
        var redirectsLeft = MAX_ZIV_CUSTOM_REDIRECTS
        while (redirectsLeft > 0) {
            val discardingRequest = HttpRequest.newBuilder(currentUri).GET().build()
            val discardingResponse = NEVER_REDIRECTING_HTTP_CLIENT.sendAsync(
                discardingRequest,
                HttpResponse.BodyHandlers.discarding()
            ).asDeferred().await()
            when (discardingResponse.statusCode()) {
                in REDIRECT_HTTP_CODES -> {
                    val nextLocation = discardingResponse.headers().firstValue("Location").getOrNull()
                    if (nextLocation == null) {
                        logger.error("Redirect without Location header encountered when getting ZIV custom ZIP")
                        return null
                    }
                    if (nextLocation.contains("://")) {
                        currentUri = URI.create(nextLocation)
                    } else {
                        // To handle relative redirects which can be returned by ZIV, such as ..//simfiles/Ben Speirs' SPEIRMIX 4/HOT RIGHT NOW [X Scale]_custom.zip
                        val relativeUri = URI(null, null, nextLocation, null, null)
                        currentUri = currentUri.resolve(relativeUri)
                    }
                    redirectsLeft--
                }
                in 200..299 -> {
                    val finalRequest = HttpRequest.newBuilder(currentUri).GET().build()
                    return NEVER_REDIRECTING_HTTP_CLIENT.sendAsync(
                        finalRequest,
                        responseBodyHandler
                    )
                }
                else -> {
                    logger.error("HTTP ${discardingResponse.statusCode()} at $currentUri")
                    return null
                }
            }
        }
        logger.error("Max redirects reached when trying to download a custom ZIV URL")
        return null
    }

    suspend fun downloadAll() {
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
            val responseFuture = if (source is SimfileSource.ZivCustomSource) {
                downloadZivCustomZip(
                    zivCustomUrl = url,
                    responseBodyHandler = HttpResponse.BodyHandlers.ofFile(destFile)
                ) ?: return
            } else {
                val request = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .GET()
                    .build()
                REDIRECTING_HTTP_CLIENT.sendAsync(
                    request,
                    HttpResponse.BodyHandlers.ofFile(destFile)
                )
            }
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
        private val REDIRECTING_HTTP_CLIENT = HttpClient
            .newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build()
        private val NEVER_REDIRECTING_HTTP_CLIENT = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NEVER) // handle ourselves
            .build()
        private val REDIRECT_HTTP_CODES = listOf(301, 302, 303, 307, 308)
        private const val MAX_ZIV_CUSTOM_REDIRECTS = 10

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
            is SimfileSource.ZivCustomSource -> "zivcustom-${simfileSource.zivId}.zip"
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
