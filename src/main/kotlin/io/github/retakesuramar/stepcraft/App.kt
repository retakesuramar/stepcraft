package io.github.retakesuramar.stepcraft

import io.klogging.NoCoLogger
import kotlinx.coroutines.runBlocking

fun main(args: Array<String>) {
    configureLogging()
    val logger = getLogger("AppKt")

    if (args.isEmpty()) {
        logger.error("Must specify IDs to process, or 'all'")
    } else {
        val specificIds = if (args.singleOrNull() == "all") emptyList() else args.toList()
        runBlocking { process(specificIds, logger) }
    }

    Thread.sleep(100) // Give logs time to write
}

private suspend fun process(specificIds: List<String>, logger: NoCoLogger) {
    val scDir = StepCraftDirectory()
    if (!scDir.checkInstallation()) return
    val globalProperties = scDir.globalProperties

    val configFilePath = globalProperties.getLibraryConfigPath()
    if (configFilePath == null) {
        logger.error("Config file path needs to be specified in global properties")
        return
    }
    val songsOutputDir = globalProperties.getSongsOutputDir()
    if (songsOutputDir == null) {
        logger.error("Output directory needs to be specified in global properties")
        return
    }

    val libraryConfig = LibraryConfig(
        configFilePath = configFilePath,
        specificIds = specificIds
    )
    val externalDirectoryManager = ExternalDirectoryManager(
        songsOutputDirectoryPathString = songsOutputDir,
        stockVideoDirectoryPathString = globalProperties.getStockVideoDir()
    )
    val songDirectoryPairs = libraryConfig.getAllSongDirectoryPairs()
    externalDirectoryManager.firstExistingSongDirectory(songDirectoryPairs)?.let {
        logger.error("Song $it (and possibly others) already exist in the output. Delete them or specify a different output directory")
        return@process
    }

    val simfilesToDownload = libraryConfig.getSimfilesToDownload()
    val videosToProduce = libraryConfig.getVideoSourcesToProduce()
    val downloadMgr = DownloadManager(
        scDir,
        simfilesToDownload,
        libraryConfig.getVideoUrlsToDownload(videosToProduce)
    )
    downloadMgr.downloadAll()

    scDir.clearWorkspace()
    scDir.decompressSimfiles(simfilesToDownload)

    val videoManager = VideoManager(
        stepCraftDirectory = scDir,
        externalDirectoryManager = externalDirectoryManager,
        videoSourcesToProduce = videosToProduce
    )
    videoManager.produceVideos()

    // Prepare staging directory (maybe in StepCraftDirectory?)
    //  * Rename any staging directories according to the song ID, unless they are part of a audioFromOtherSource or otherSimfile, in which case duplicate
    // ChartManager (metadata manipulation)
    // SongsOutputDirectory (installation)
    // Startup videos (StartupVideoDirectory)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
