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
    val downloadMgr = DownloadManager(
        scDir,
        libraryConfig.getSimfilesToDownload(),
        libraryConfig.getVideoUrlsToDownload()
    )
    downloadMgr.downloadAll()

    // StepCraftDirectory (decompression to staging)
    // VideoManager (production - produced videos go into the staging)
    // ChartManager (metadata manipulation)
    // StepManiaDirectory (installation)
    // Startup videos (StepManiaDirectory / VideoManager)
    // Cleanup (of staging area)

    logger.debug("finished the process")
}
