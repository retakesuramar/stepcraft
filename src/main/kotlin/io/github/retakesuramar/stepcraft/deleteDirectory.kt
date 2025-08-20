package io.github.retakesuramar.stepcraft

import java.nio.file.Files
import java.nio.file.Path

fun deleteDirectory(directory: Path) {
    Files.newDirectoryStream(directory).use {
        val directoriesAndFiles = it.groupBy(Files::isDirectory)
        directoriesAndFiles[false]?.forEach { file ->
            Files.delete(file)
        }
        directoriesAndFiles[true]?.forEach { subdirectory ->
            deleteDirectory(subdirectory)
        }
    }
    Files.delete(directory)
}
