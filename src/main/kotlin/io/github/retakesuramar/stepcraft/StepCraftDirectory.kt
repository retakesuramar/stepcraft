package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path

class StepCraftDirectory {
    private val logger = getLogger(this)
    private val stepCraftDirectory = Path.of(System.getProperty("user.home")).resolve(".stepcraft")
    private val cacheDirectory = stepCraftDirectory.resolve("cache")
    private val downloadLogDirectory = stepCraftDirectory.resolve("download-logs")
    private val stagingDirectory = stepCraftDirectory.resolve("staging")
    private val baselineLibraryConfig = stepCraftDirectory.resolve("baseline-library-config.json")

    val globalProperties = GlobalProperties(stepCraftDirectory.resolve("global.properties"))

    fun checkInstallation(): Boolean {
        if (!Files.exists(stepCraftDirectory) || !Files.isDirectory(stepCraftDirectory)) {
            logger.error("~/.stepcraft not found or not a directory")
            return false
        }
        if (!Files.exists(cacheDirectory) || !Files.isDirectory(cacheDirectory)) {
            logger.error("~/.stepcraft/cache not found or not a directory")
            return false
        }
        if (!Files.exists(downloadLogDirectory) || !Files.isDirectory(downloadLogDirectory)) {
            logger.error("~/.stepcraft/download-logs not found or not a directory")
            return false
        }
        if (!Files.exists(stagingDirectory) || !Files.isDirectory(stagingDirectory)) {
            logger.error("~/.stepcraft/staging not found or not a directory")
            return false
        }

        return globalProperties.checkInstallation()
    }

    fun getBaselineLibraryConfigPath() = baselineLibraryConfig.takeIf{Files.exists(it) && !Files.isDirectory(it)}

    fun getDestFile(filename: String) = cacheDirectory.takeIf{Files.exists(it) && !Files.isDirectory(it)}
        ?.resolve(filename)
        ?.takeIf{!Files.exists(it)}

    fun getVideoDownloadLogFile(videoFilename: String) : Path {
        val logfile = downloadLogDirectory.resolve("vdl-$videoFilename.log")
        if (Files.exists(logfile)) {
            Files.delete(logfile)
        }
        return logfile
    }
}
