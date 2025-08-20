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

private fun moveOrCopyDirectory(sourceDirectory: Path, destDirectory: Path, moveFiles: Boolean) {
    if (!Files.exists(destDirectory)) {
        Files.createDirectory(destDirectory)
    }
    Files.newDirectoryStream(sourceDirectory).use {
        val directoriesAndFiles = it.groupBy(Files::isDirectory)
        directoriesAndFiles[false]?.forEach { sourceFile ->
            val fileName = sourceFile.fileName.toString()
            val destFile = destDirectory.resolve(fileName)
            if (moveFiles) {
                Files.move(sourceFile, destFile)
            } else {
                Files.copy(sourceFile, destFile)
            }
        }
        directoriesAndFiles[true]?.forEach { sourceSubdirectory ->
            val dirName = sourceSubdirectory.fileName.toString()
            val destSubdirectory = destDirectory.resolve(dirName)
            moveOrCopyDirectory(sourceSubdirectory, destSubdirectory, moveFiles)
        }
    }
}

fun moveDirectory(sourceDirectory: Path, destDirectory: Path) {
    moveOrCopyDirectory(sourceDirectory, destDirectory, true)
    deleteDirectory(sourceDirectory)
}

fun copyDirectory(sourceDirectory: Path, destDirectory: Path) {
    moveOrCopyDirectory(sourceDirectory, destDirectory, false)
}
