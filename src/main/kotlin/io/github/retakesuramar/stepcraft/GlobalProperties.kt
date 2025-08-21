package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path

class GlobalProperties(private val propertiesFile: Path) {
    private val logger = getLogger(this)

    fun checkInstallation(): Boolean {
        if (!Files.exists(propertiesFile) || Files.isDirectory(propertiesFile)) {
            logger.error("${propertiesFile} not found or was a directory")
            return false
        }
        val lines = Files.readAllLines(propertiesFile)
        if (!lines.any{it.startsWith(Key.SONGS_OUTPUT_DIR.internalName + "=")}) {
            logger.error("${Key.SONGS_OUTPUT_DIR.internalName} not found in ${propertiesFile}")
            return false
        }
         if (!lines.any{it.startsWith(Key.LIBRARY_CONFIG_PATH.internalName + "=")}) {
            logger.error("${Key.LIBRARY_CONFIG_PATH.internalName} not found in ${propertiesFile}")
            return false
        }
        return true
    }

    private fun getProperty(keyName: String) = Files.readAllLines(propertiesFile)
        .firstOrNull{it.startsWith("$keyName=")}
        ?.substringAfter("=")
    fun getSongsOutputDir() = getProperty(Key.SONGS_OUTPUT_DIR.internalName)
    fun getIntroVideosOutputDir() = getProperty(Key.INTRO_VIDEOS_OUTPUT_DIR.internalName)
    fun getLibraryConfigPath() = getProperty(Key.LIBRARY_CONFIG_PATH.internalName)
    fun getStockVideoDir() = getProperty(Key.STOCK_VIDEO_DIR.internalName)
    fun getFfmpegPath() = getProperty(Key.FFMPEG_PATH.internalName) ?: "ffmpeg"
    fun getYtDlpPath() = getProperty(Key.YTDLP_PATH.internalName) ?: "yt-dlp"

    private enum class Key(val internalName: String) {
        SONGS_OUTPUT_DIR("SONGS_OUTPUT_DIR"),
        INTRO_VIDEOS_OUTPUT_DIR("INTRO_VIDEOS_OUTPUT_DIR"),
        LIBRARY_CONFIG_PATH("LIBRARY_CONFIG_PATH"),
        STOCK_VIDEO_DIR("STOCK_VIDEO_DIR"),
        FFMPEG_PATH("FFMPEG_PATH"),
        YTDLP_PATH("YTDLP_PATH")
    }
}
