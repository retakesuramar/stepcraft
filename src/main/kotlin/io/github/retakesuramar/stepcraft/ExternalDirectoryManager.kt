package io.github.retakesuramar.stepcraft

import io.github.retakesuramar.stepcraft.domain_model.SimfileSource
import io.github.retakesuramar.stepcraft.domain_model.VideoSourceOrigin
import io.klogging.logger
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.isDirectory

class ExternalDirectoryManager(
    songsOutputDirectoryPathString: String,
    stockVideoDirectoryPathString: String?,
    introVideoDirectoryPathString: String?
) {
    private val logger = getLogger(this)

    private val songsOutputDirectory = Path.of(songsOutputDirectoryPathString)
    private val stockVideoDirectory = stockVideoDirectoryPathString?.let{Path.of(it)}
    private val introVideoDirectory = introVideoDirectoryPathString?.let{Path.of(it)}

    fun getStockVideo(videoSourceOrigin: VideoSourceOrigin.StockVideoSource)
        = stockVideoDirectory?.resolve(videoSourceOrigin.videoPack)?.resolve(videoSourceOrigin.videoName)

    fun firstExistingSongDirectory(
        songDirectoryStructure: Map<String,List<Pair<String, SimfileSource>>>
    ) : String? {
        for ((group, idsAndSources) in songDirectoryStructure) {
            for ((id, _) in idsAndSources) {
                val existingSongDirectory = songsOutputDirectory.resolve(group).resolve(id)
                if (Files.exists(existingSongDirectory)) {
                    return id
                }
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
                moveDirectory(sourceSongDirectory, destSongDirectory)
            }
        }
    }

    fun getInstalledSong(songId: String, songGroup: String) = songsOutputDirectory.resolve(songGroup).resolve(songId)
    fun getIntroVideoDirectory(songId: String) = introVideoDirectory?.resolve(songId)

    fun createIntroVideoDirectoryRootLua() {
        val safeIntroVideoDirectory = introVideoDirectory ?: return logger.error("Tried to create root lua for intro videos, but intro video directory not configured")
        val introVideoDirectories = Files.newDirectoryStream(safeIntroVideoDirectory).use { dirStream ->
            dirStream.filter { it.isDirectory() }
        }.map{it.fileName.toString()}

        val rootLuaLines = mutableListOf<String>()
        rootLuaLines.add("local Intro = {")
        introVideoDirectories.dropLast(1).forEach {
            val line = "    \"$it\","
            rootLuaLines.add(line)
        }
        rootLuaLines.addAll(listOf(
            "    \"${introVideoDirectories.last()}\"",
            "}",
            "",
            "return Def.ActorFrame {",
            """    loadfile( THEME:GetPathB("ScreenInit", "overlay/"..Intro[math.random(1,#Intro)]) )()""",
            "}"
        ))
        Files.write(
            safeIntroVideoDirectory.resolve("default.lua"),
            rootLuaLines
        )
    }

    fun firstExistingInputVideoDirectory(
        songIds: List<String>
    ) : String? {
        val safeIntroVideoDirectory = introVideoDirectory ?: return null
        for (songId in songIds) {
            val existingIntroVideoDirectory = safeIntroVideoDirectory.resolve(songId)
            if (Files.exists(existingIntroVideoDirectory)) {
                return songId
            }
        }
        return null
    }

    fun introVideoRootLuaExists() = introVideoDirectory?.resolve("default.lua")?.let{Files.exists(it)} == true

    fun checkForStockVideoPackDependencies(stockVideoPackDependencies: Map<String,String>): Boolean {
        val safeStockVideoDirectory = stockVideoDirectory ?: return false
        for ((videoPack, whereToGet) in stockVideoPackDependencies) {
            val videoPackDirectory = safeStockVideoDirectory.resolve(videoPack)
            if (!Files.exists(videoPackDirectory)) {
                logger.error("Stock video pack directory ${videoPackDirectory} not found. $whereToGet")
                return false
            }
        }
        return true
    }
}
