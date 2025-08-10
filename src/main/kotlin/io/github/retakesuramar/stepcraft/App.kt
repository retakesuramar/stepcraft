package io.github.retakesuramar.stepcraft

import kotlinx.coroutines.runBlocking

fun main(args: Array<String>) {
    configureLogging()

    runBlocking {process()}

    Thread.sleep(100) // Give logs time to write
}

private suspend fun process() {
    val logger = getLogger("AppKt")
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
        baselineConfigFilePath = scDir.getBaselineLibraryConfigPath()?.toString()
    )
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

    val externalDirectoryManager = ExternalDirectoryManager(
        songsOutputDirectoryPathString = songsOutputDir,
        stockVideoDirectoryPathString = globalProperties.getStockVideoDir()
    )
    val videoManager = VideoManager(
        stepCraftDirectory = scDir,
        externalDirectoryManager = externalDirectoryManager,
        videoSourcesToProduce = videosToProduce
    )
    videoManager.produceVideos()

    // Prepare staging directory (maybe in SongsOutputDirectory?)
    //  * Rename any staging directories according to the song ID, unless they are part of a audioFromOtherSource or otherSimfile, in which case duplicate
    //  * For any song that's going to be modified which was not downloaded, create the dir and copy files from outfox
    // ChartManager (metadata manipulation)
    // SongsOutputDirectory (installation)
    // Startup videos (StartupVideoDirectory)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
