package io.github.retakesuramar.stepcraft

import kotlinx.coroutines.runBlocking
import kotlin.math.log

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

    scDir.clearStaging()
    scDir.decompressSimfiles(simfilesToDownload)

    // VideoManager (production - produced videos go into a staging subdir - files named according to the song ID)
    //  * cuts
    //  * makeSeamless
    // Prepare staging directory (maybe in StepManiaDirectory?)
    //  * Rename any staging directories according to the song ID, unless they are part of a audioFromOtherSource or otherSimfile, in which case duplicate
    //  * For any song that's going to be modified which was not downloaded, create the dir and copy files from outfox
    //  * We may need some staging subdirs such as /staging/outputSongs, /staging/downloaded, /staging/producedVideos
    // ChartManager (metadata manipulation)
    // StepManiaDirectory (installation)
    // Startup videos (StepManiaDirectory / VideoManager)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
