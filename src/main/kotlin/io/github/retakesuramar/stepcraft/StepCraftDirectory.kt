package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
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
            val targetDirectoryRelativePath = simfile.getStockroomDirectoryRelativePath()
            val targetDirectory = stockRoomDirectory.resolve(targetDirectoryRelativePath)
            if (!Files.exists(targetDirectory)) {
                Files.createDirectory(targetDirectory)
            }
            unzip(zipFile, targetDirectory)
        }
    }

    fun getVideoOutputFile(filename: String) = videoOutputDirectory.resolve(filename)

    fun addSongsToStaging(
        songDirectoryStructure: Map<String,Pair<String, SimfileSource>>,
        needToDuplicate: Set<SimfileSource>
    ) {
        for ((group, idAndSource) in songDirectoryStructure) {
            val (id, source) = idAndSource
            val sourcePath = stockRoomDirectory.resolve(source.getStockroomDirectoryRelativePath())
            val destPath = stagingDirectory.resolve(group).resolve(id)
            if (needToDuplicate.contains(source)) {
                Files.copy(sourcePath, destPath)
            } else {
                Files.move(sourcePath, destPath)
            }
        }
    }

    fun getStockroomVideo(simfileSource: SimfileSource): Path? {
        val directoryPath = stockRoomDirectory.resolve(simfileSource.getStockroomDirectoryRelativePath())
        return Files.newDirectoryStream(directoryPath).use { dirStream ->
            val videos = dirStream.filter {
                it.fileName.toString().endsWith(".mp4", ignoreCase = true)
                        || it.fileName.toString().endsWith(".avi", ignoreCase = true)
            }
            if (videos.size > 1) {
                logger.error("simfile found with multiple videos, for example ${videos[0].fileName}")
            }
            videos.firstOrNull()
        }
    }

    fun getStockroomAudio(simfileSource: SimfileSource): Path? {
        val directoryPath = stockRoomDirectory.resolve(simfileSource.getStockroomDirectoryRelativePath())
        return Files.newDirectoryStream(directoryPath).use { dirStream ->
            val audioFiles = dirStream.filter {
                it.fileName.toString().endsWith(".ogg", ignoreCase = true)
                        || it.fileName.toString().endsWith(".mp3", ignoreCase = true)
            }
            if (audioFiles.size > 1) {
                logger.error("simfile found with multiple audio files, for example ${audioFiles[0].fileName}")
            }
            audioFiles.firstOrNull()
        }
    }

    fun getSongStagingDirectory(songId: String, songGroupName: String): Path
        = stagingDirectory.resolve(songGroupName).resolve(songId)
}
