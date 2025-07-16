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
    val downloadMgr = DownloadManager(
        scDir,
        simfilesToDownload,
        libraryConfig.getVideoUrlsToDownload()
    )
    downloadMgr.downloadAll()

    scDir.clearStaging()
    scDir.decompressSimfiles(simfilesToDownload)

    // VideoManager (production - produced videos go into the staging)
    //  * Cuts
    //  * makeSeamless
    //  * Concatenation?
    // ChartManager (metadata manipulation)
    // StepManiaDirectory (installation)
    // Startup videos (StepManiaDirectory / VideoManager)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
