package io.github.retakesuramar.stepcraft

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
    val libraryConfig = LibraryConfig(globalProperties.getLibraryConfigPath(), scDir.getBaselineLibraryConfigPath())
    val downloadMgr = DownloadManager(
        scDir,
        libraryConfig.getSimfilesToDownload(),
        libraryConfig.getVideoUrlsToDownload()
    )
    downloadMgr.downloadAll()
    logger.debug("hello world")
}
