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
        try {
            runBlocking { process(specificIds, logger) }
        } finally {
            Thread.sleep(100) // Give logs time to write
        }
    }
}

private suspend fun process(specificIds: List<String>, logger: NoCoLogger) {
    // 1. INITIAL SETUP AND VERIFICATION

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
    val numSongs = libraryConfig.numSongs()
    if (numSongs == 0) {
        logger.error("No songs in scope. Check the IDs supplied match those in the config file")
        return
    } else if (numSongs < specificIds.size) {
        logger.warn("Some specific IDs supplied were not found in the library config. You should check the IDs supplied")
    }

    // TODO: Support different group dimensions, probably passed on the command line; it will require stats.xml manipulation to change dimension
    val groupDimension = libraryConfig.getDefaultGroupDimension()
    if (!libraryConfig.checkGroupDimensionIsValid(groupDimension)) return

    val stockVideoDir = globalProperties.getStockVideoDir()
    if ((stockVideoDir == null) && libraryConfig.anySongHasStockVideo()) {
        logger.error("A song has a stock video but the stock video path was not provided")
        return
    }
    val introVideosOutputDir = globalProperties.getIntroVideosOutputDir()
    val songIdsWithIntroVideos = libraryConfig.songsWithIntroVideos()
    if ((introVideosOutputDir == null) && songIdsWithIntroVideos.isNotEmpty()) {
        logger.error("A song has an intro video but the intro video output directory was not provided")
        return
    }

    val externalDirectoryManager = ExternalDirectoryManager(
        songsOutputDirectoryPathString = songsOutputDir,
        stockVideoDirectoryPathString = stockVideoDir,
        introVideoDirectoryPathString = introVideosOutputDir
    )
    val songDirectoryStructure = libraryConfig.getSongDirectoryStructure(groupDimension)
    externalDirectoryManager.firstExistingSongDirectory(songDirectoryStructure)?.let {
        logger.error("Song $it (and possibly others) already exist in the song output directory. Delete them or specify a different output directory")
        return@process
    }
    if (introVideosOutputDir != null) {
        externalDirectoryManager.firstExistingInputVideoDirectory(songIdsWithIntroVideos)?.let {
            logger.error("Song $it (and possibly others) already exist in the intro video output directory. Delete them or specify a different output directory")
            return@process
        }
        if (songIdsWithIntroVideos.isNotEmpty() && externalDirectoryManager.introVideoRootLuaExists()) {
            logger.error("A song has an intro video but default.lua already exists in the intro video output directory")
            return
        }
    }

    if (stockVideoDir != null) {
        val relevantStockVideoPackDependencies = libraryConfig.getRelevantStockVideoPackDependencies()
        if (!externalDirectoryManager.checkForStockVideoPackDependencies(relevantStockVideoPackDependencies)) return
    }

    // 2. DOWNLOADS

    val simfilesToDownload = libraryConfig.getSimfilesToDownload()
    val videosToProduce = libraryConfig.getVideoSourcesToProduce()
    val downloadMgr = DownloadManager(
        scDir,
        simfilesToDownload,
        libraryConfig.getVideoUrlsToDownload(videosToProduce),
        globalProperties.getYtDlpPath()
    )
    downloadMgr.downloadAll()

    // 3. DECOMPRESSION

    scDir.clearWorkspace()
    scDir.decompressSimfiles(simfilesToDownload)

    // 4. VIDEO PRODUCTION

    val videoManager = VideoManager(
        stepCraftDirectory = scDir,
        externalDirectoryManager = externalDirectoryManager,
        videoSourcesToProduce = videosToProduce,
        ffmpegPath = globalProperties.getFfmpegPath()
    )
    videoManager.produceVideos()

    // 5. STAGING SETUP

    val needToDuplicate = libraryConfig.checkIfNeedToDuplicate(simfilesToDownload.toSet())
    scDir.addSongsToStaging(songDirectoryStructure, needToDuplicate)

    val songDirectoriesWithOverriddenVideos = libraryConfig.getSongDirectoriesWithOverriddenVideos(groupDimension)
    scDir.deleteStagingVideos(songDirectoriesWithOverriddenVideos)
    
    // 6. MANIPULATION

    val songManipulationList = libraryConfig.getSongManipulations(groupDimension, scDir::getSongStagingDirectory, scDir::getStockroomAudio, scDir::getFinalVideoOutputFile)
    val chartManager = ChartManager()
    for ((songId, songDirectory, songManipulations) in songManipulationList) {
        val result = chartManager.applyManipulations(songId, songDirectory, songManipulations)
        if (!result) return
    }

    // 7. INSTALLATION

    val stagingGroupDirectories = scDir.getAllStagingGroupDirectories()
    externalDirectoryManager.installGroupContents(sourceGroupDirectories = stagingGroupDirectories)

    // 8. INTRO VIDEOS

    val songsWithIntroVideos = libraryConfig.getSongsWithIntroVideos(
        groupDimension = groupDimension,
        pathResolver = externalDirectoryManager::getInstalledSong
    )
    for (songWithIntroVideo in songsWithIntroVideos) {
        val (songId, songDirectory, offset) = songWithIntroVideo
        val introVideoDirectory = externalDirectoryManager.getIntroVideoDirectory(songId) ?: return logger.error("Specified an intro video but did not specify intro video directory")
        videoManager.createIntroVideo(songDirectory, introVideoDirectory, offset)
    }
    if (songsWithIntroVideos.isNotEmpty()) externalDirectoryManager.createIntroVideoDirectoryRootLua()

    // 9. CLEANUP

    scDir.deleteWorkspace()

    logger.info("finished the process")
}
