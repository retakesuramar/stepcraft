package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory

class ExternalDirectoryManager(
    songsOutputDirectoryPathString: String,
    stockVideoDirectoryPathString: String?
) {
    private val songsOutputDirectory = Path.of(songsOutputDirectoryPathString)
    private val stockVideoDirectory = stockVideoDirectoryPathString?.let{Path.of(it)}

    fun getStockVideo(videoSourceOrigin: VideoSourceOrigin.StockVideoSource)
        = stockVideoDirectory?.resolve(videoSourceOrigin.videoPack)?.resolve(videoSourceOrigin.videoName)

    fun firstExistingSongDirectory(
        songDirectoryStructure: Map<String,Pair<String, SimfileSource>>
    ) : String? {
        for ((group, idAndSource) in songDirectoryStructure) {
            val (id, _) = idAndSource
            val existingSongDirectory = songsOutputDirectory.resolve(group).resolve(id)
            if (Files.exists(existingSongDirectory)) {
                return id
            }
        }
        return null
    }

    fun installGroupContents(
        sourceGroupDirectories: List<Path>
    ) {
        for (sourceGroupDirectory in sourceGroupDirectories) {
            val groupDirectoryName = sourceGroupDirectory.fileName
            val destGroupDirectory = songsOutputDirectory.resolve(groupDirectoryName)
            if (!Files.exists(destGroupDirectory)) {
                Files.createDirectory(destGroupDirectory)
            }
            val sourceSongDirectories = Files.newDirectoryStream(sourceGroupDirectory).use { dirStream ->
                dirStream.filter { it.isDirectory() }
            }
            for (sourceSongDirectory in sourceSongDirectories) {
                val songDirectoryName = sourceSongDirectory.fileName
                val destSongDirectory = destGroupDirectory.resolve(songDirectoryName)
                Files.move(sourceSongDirectory, destSongDirectory)
            }
        }
    }
}
