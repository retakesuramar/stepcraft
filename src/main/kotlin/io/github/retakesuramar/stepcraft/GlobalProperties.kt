package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path

class GlobalProperties(private val propertiesFile: Path) {
    private val logger = getLogger(this)

    fun checkInstallation(): Boolean {
        if (!Files.exists(propertiesFile) || Files.isDirectory(propertiesFile)) {
            logger.error("${propertiesFile} not found or was a directory")
            return false
        }
        val lines = Files.readAllLines(propertiesFile)
        if (!lines.any{it.startsWith(Key.OUTFOX_DIR.internalName + "=")}) {
            logger.error("${Key.OUTFOX_DIR.internalName} not found in ${propertiesFile}")
            return false
        }
         if (!lines.any{it.startsWith(Key.LIBRARY_CONFIG_PATH.internalName + "=")}) {
            logger.error("${Key.LIBRARY_CONFIG_PATH.internalName} not found in ${propertiesFile}")
            return false
        }
        return true
   }

   private fun getProperty(keyName: String) = Files.readAllLines(propertiesFile)
       .firstOrNull{it.startsWith("$keyName=")}
       ?.substringAfter("=")
   fun getOutfoxDir() = getProperty(Key.OUTFOX_DIR.internalName)
   fun getLibraryConfigPath() = getProperty(Key.LIBRARY_CONFIG_PATH.internalName)

    private enum class Key(val internalName: String) {
        OUTFOX_DIR("OUTFOX_DIR"),
        LIBRARY_CONFIG_PATH("LIBRARY_CONFIG_PATH")
    }
}
