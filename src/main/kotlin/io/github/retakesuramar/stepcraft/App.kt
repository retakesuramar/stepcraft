package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.chart_manager.ChartManager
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
    // TODO: Support different group dimensions, probably passed on the command line
    val groupDimension = libraryConfig.getDefaultGroupDimension()
    if (!libraryConfig.checkGroupDimensionIsValid(groupDimension)) return

    val externalDirectoryManager = ExternalDirectoryManager(
        songsOutputDirectoryPathString = songsOutputDir,
        stockVideoDirectoryPathString = globalProperties.getStockVideoDir()
    )
    val songDirectoryStructure = libraryConfig.getSongDirectoryStructure(groupDimension)
    externalDirectoryManager.firstExistingSongDirectory(songDirectoryStructure)?.let {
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

    val needToDuplicate = libraryConfig.checkIfNeedToDuplicate(simfilesToDownload.toSet())
    scDir.addSongsToStaging(songDirectoryStructure, needToDuplicate)

    val songManipulationList = libraryConfig.getSongManipulations(groupDimension, scDir::getSongStagingDirectory, scDir::getStockroomAudio)
    val chartManager = ChartManager()
    for ((songId, songDirectory, songManipulations) in songManipulationList) {
        chartManager.applyManipulations(songId, songDirectory, songManipulations)
    }
    // ChartManager (metadata manipulation)
    //  - title/artist/genre override
    //  - video override for actual video
    //  - video override: chart offset
    //  - video override: speed mod
    //  - video override: video offset
    //  - video override: loop
    //  - convert chart
    //  - audio from other source
    // SongsOutputDirectory (installation)
    // Startup videos (StartupVideoDirectory)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
