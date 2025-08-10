package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream

class StepCraftDirectory {
    private val logger = getLogger(this)
    private val stepCraftDirectory = Path.of(System.getProperty("user.home")).resolve(".stepcraft")
    private val cacheDirectory = stepCraftDirectory.resolve("cache")
    private val downloadLogDirectory = stepCraftDirectory.resolve("download-logs")
    private val workspaceDirectory = stepCraftDirectory.resolve("workspace")
    private val stockRoomDirectory = workspaceDirectory.resolve("stockroom")
    private val stagingDirectory = workspaceDirectory.resolve("staging")
    private val videoOutputDirectory = workspaceDirectory.resolve("video-output")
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

        return globalProperties.checkInstallation()
    }

    fun getBaselineLibraryConfigPath() = baselineLibraryConfig.takeIf{Files.exists(it) && !Files.isDirectory(it)}

    fun getCacheFileIfNotExists(filename: String) = cacheDirectory.takeIf{Files.exists(it) && Files.isDirectory(it)}
        ?.resolve(filename)
        ?.takeIf{!Files.exists(it)}

    fun getCacheFileIfExists(filename: String) = cacheDirectory.takeIf{Files.exists(it) && Files.isDirectory(it)}
        ?.resolve(filename)
        ?.takeIf{Files.exists(it)}

    fun getVideoDownloadLogFile(videoFilename: String) : Path {
        val logfile = downloadLogDirectory.resolve("vdl-$videoFilename.log")
        if (Files.exists(logfile)) {
            Files.delete(logfile)
        }
        return logfile
    }

    fun clearWorkspace() {
        if (Files.exists(workspaceDirectory)) {
            Files.delete(workspaceDirectory)
        }
        Files.createDirectory(workspaceDirectory)
        Files.createDirectory(stockRoomDirectory)
        Files.createDirectory(stagingDirectory)
        Files.createDirectory(videoOutputDirectory)
    }

    private fun unzip(zipFilePath: Path, targetDir: Path) {
        ZipInputStream(Files.newInputStream(zipFilePath)).use { zipInputStream ->
            while (true) {
                val entry = zipInputStream.nextEntry ?: break

                val extractedFilePath = targetDir.resolve(entry.name)

                if (entry.isDirectory) {
                    Files.createDirectories(extractedFilePath)
                } else {
                    Files.createDirectories(extractedFilePath.parent)
                    Files.newOutputStream(extractedFilePath).use { outputStream ->
                        val buffer = ByteArray(1024)
                        var bytesRead: Int
                        while (zipInputStream.read(buffer).also { bytesRead = it } != -1) {
                            outputStream.write(buffer, 0, bytesRead)
                        }
                    }
                }

                zipInputStream.closeEntry()
            }
        }
    }

    fun decompressSimfiles(simfiles: List<SimfileSource>) {
        for (simfile in simfiles) {
            val zipFilename = DownloadManager.getSimfileFilename(simfile)
            val zipFile = cacheDirectory.resolve(zipFilename)
            if (!Files.exists(zipFile)) {
                logger.error("Could not find downloaded ZIP file $zipFilename")
                continue
            }
            if (simfile !is SimfileSource.ZivSource) {
                // DDRUK sources require special code because we need to create separate folders for each song within the pack
                error("Cannot handle DDRUK sources yet")
            }
            val targetDirectoryName = simfile.zivId.toString()
            val targetDirectory = stockRoomDirectory.resolve(targetDirectoryName)
            if (!Files.exists(targetDirectory)) {
                Files.createDirectory(targetDirectory)
            }
            unzip(zipFile, targetDirectory)
        }
    }

    fun getVideoOutputFile(filename: String) = videoOutputDirectory.resolve(filename)
}
