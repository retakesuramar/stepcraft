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

fun flatten(directory: Path, subdirectory: Path) {
    Files.newDirectoryStream(subdirectory).use {
        it.forEach { dirEntry ->
            val fileName = dirEntry.fileName.toString()
            val destPath = directory.resolve(fileName)
            Files.move(dirEntry, destPath)
        }
    }
    Files.delete(subdirectory)
}
