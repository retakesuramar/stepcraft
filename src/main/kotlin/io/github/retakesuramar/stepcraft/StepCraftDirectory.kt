package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipInputStream
import kotlin.io.path.isDirectory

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

    private fun deleteIfZeroLength(path: Path) {
        if (Files.exists(path)) {
            val size = Files.size(path)
            if (size == 0L) {
                Files.delete(path)
            }
        }
    }

    fun getCacheFileIfNotExists(filename: String) = cacheDirectory.takeIf{Files.exists(it) && Files.isDirectory(it)}
        ?.resolve(filename)
        ?.also{deleteIfZeroLength(it)}
        ?.takeIf{!Files.exists(it)}

    fun getCacheFileIfExists(filename: String) = cacheDirectory.takeIf{Files.exists(it) && Files.isDirectory(it)}
        ?.resolve(filename)
        ?.also{deleteIfZeroLength(it)}
        ?.takeIf{Files.exists(it)}

    fun getVideoDownloadLogFile(videoFilename: String) : Path {
        val logfile = downloadLogDirectory.resolve("vdl-$videoFilename.log")
        if (Files.exists(logfile)) {
            Files.delete(logfile)
        }
        return logfile
    }

    fun clearWorkspace() {
        deleteWorkspace()
        Files.createDirectory(workspaceDirectory)
        Files.createDirectory(stockRoomDirectory)
        Files.createDirectory(stagingDirectory)
        Files.createDirectory(videoOutputDirectory)
    }

    fun deleteWorkspace() {
        if (Files.exists(workspaceDirectory)) {
            deleteDirectory(workspaceDirectory)
        }
    }

    // This is to handle potentially malicious ZIP files which have "../" components
    private fun safeResolve(base: Path, relative: String): Path {
        val result = base.resolve(relative).normalize()
        if (!result.startsWith(base)) throw IOException("Blocked writing outside target dir, ZIP may be compromised")
        return result
    }

    private fun unzip(zipFilePath: Path, targetDir: Path, onlySong: String?) {
        Files.createDirectories(targetDir)
        ZipInputStream(Files.newInputStream(zipFilePath)).use { zipInputStream ->
            while (true) {
                val entry = zipInputStream.nextEntry ?: break
                val entryPathStr = entry.name.replace("\\", "/").trim('/')

                val shouldExtract = if (onlySong != null) {
                    val entryPathParts = entryPathStr.split("/")
                    ((entryPathParts.size >= 2) && (entryPathParts[0] == onlySong)) // i.e. it's something like /SongName/Song.sm
                } else true
                if (!shouldExtract) {
                    zipInputStream.closeEntry()
                    continue
                }

                val extractedFilePath = if (onlySong == null) {
                    safeResolve(targetDir, entryPathStr)
                } else {
                    val simplifiedEntryPathStr = entryPathStr.split("/")
                        .drop(1) // drop the song name dir
                        .joinToString("/")
                    safeResolve(targetDir, simplifiedEntryPathStr)
                }

                if (entry.isDirectory) {
                    Files.createDirectories(extractedFilePath)
                } else {
                    Files.createDirectories(extractedFilePath.parent)
                    try {
                        Files.newOutputStream(extractedFilePath).use { outputStream ->
                            val buffer = ByteArray(8192)
                            var bytesRead: Int
                            while (zipInputStream.read(buffer).also { bytesRead = it } != -1) {
                                outputStream.write(buffer, 0, bytesRead)
                            }
                        }
                    } catch (ex: Exception) {
                        logger.error("Error when downloading a ZIP file, it may be corrupted. Path: $zipFilePath")
                        throw ex
                    }
                }

                zipInputStream.closeEntry()
            }
        }
    }

    private fun flattenIfNeeded(directory: Path) {
        Files.newDirectoryStream(directory).use { dirStream ->
            val entryList = dirStream.toList().filter {
                it.fileName.toString() != "__MACOSX"
            }
            val singleEntry = entryList.singleOrNull()
            if ((singleEntry != null) && singleEntry.isDirectory()) {
                flatten(directory, singleEntry)
            }
        }
    }

    fun decompressSimfiles(simfiles: List<SimfileSource>) {
        for (simfile in simfiles) {
            val zipFilename = DownloadManager.getZipFilename(simfile)
            val zipFile = cacheDirectory.resolve(zipFilename)
            if (!Files.exists(zipFile)) {
                logger.error("Could not find downloaded ZIP file $zipFilename")
                continue
            }
            val targetDirectory = stockRoomDirectory.resolve(simfile.getStockroomDirectoryName())
            if (!Files.exists(targetDirectory)) {
                Files.createDirectory(targetDirectory)
            }
            val onlySong = (simfile as? SimfileSource.DdrukSource)?.songName
            unzip(zipFile, targetDirectory, onlySong)
            flattenIfNeeded(targetDirectory)
        }
    }

    fun getVideoOutputFile(filename: String) = videoOutputDirectory.resolve(filename)
    fun getFinalVideoOutputFile(songId: String) = listOf("mp4", "avi", "mpg").firstNotNullOf {
        val filename = "$songId.$it"
        val candidatePath = getVideoOutputFile(filename)
        if (Files.exists(candidatePath)) candidatePath else null
    }

    fun addSongsToStaging(
        songDirectoryStructure: Map<String,List<Pair<String, SimfileSource>>>,
        needToDuplicate: Set<SimfileSource>
    ) {
        for ((group, idsAndSources) in songDirectoryStructure) {
            for ((id, source) in idsAndSources) {
                val sourcePath = stockRoomDirectory.resolve(source.getStockroomDirectoryName())
                val destPath = stagingDirectory.resolve(group).resolve(id)
                val groupPath = stagingDirectory.resolve(group)
                if (!Files.exists(groupPath)) {
                    Files.createDirectory(groupPath)
                }
                if (needToDuplicate.contains(source)) {
                    copyDirectory(sourcePath, destPath)
                } else {
                    moveDirectory(sourcePath, destPath)
                }
            }
        }
    }

    fun deleteStagingVideos(
        songDirectoriesWithVideos: Map<String,List<String>>
    ) {
        val videoExtensions = listOf(".avi", ".mp4", ".mpg")
        for ((group,songIds) in songDirectoriesWithVideos) {
            for (songId in songIds) {
                val songStagingDirectory = stagingDirectory.resolve(group).resolve(songId)
                Files.newDirectoryStream(songStagingDirectory).use { dirStream ->
                    dirStream.filter{ path ->
                        videoExtensions.any {
                            path.fileName.toString().endsWith(it)
                        }
                    }
                }.forEach {
                    Files.delete(it)
                }
            }
        }
    }

    fun getStockroomVideo(simfileSource: SimfileSource): Path? {
        val directoryPath = stockRoomDirectory.resolve(simfileSource.getStockroomDirectoryName())
        return BestFileFinder.getBestVideoFile(directoryPath)
    }

    fun getStockroomAudio(simfileSource: SimfileSource): Path? {
        val directoryPath = stockRoomDirectory.resolve(simfileSource.getStockroomDirectoryName())
        return BestFileFinder.getBestMusicFile(directoryPath)
    }

    fun getSongStagingDirectory(songId: String, songGroupName: String): Path
        = stagingDirectory.resolve(songGroupName).resolve(songId)

    fun getAllStagingGroupDirectories() = Files.newDirectoryStream(stagingDirectory).use { dirStream ->
        dirStream.filter { it.isDirectory() }
    }
}
