StepCraft is a command-line tool to automatically generate StepMania song libraries based on downloading existing simfiles and manipulating them in various ways.

StepCraft takes its input from a Library Config file, which contains data such as

 - Where to download simfiles from (currently supported: Zenius i Vanisher or DDRUK)
 - What group to put them in
 - Overrides for title, artist and genre
 - Overrides for song videos, including:
   - Downloading videos from live YouTube or archived YouTube (using `yt-dlp`), using local videos or videos from other simfiles
   - Applying various manipulations to videos (using `ffmpeg`), such as cutting them, merging them, and making videos seamless
   - Setting chart metadata for videos, such as whether videos loop or not, the rate at which they play, and offset within the chart
 - Getting audio from another simfile (useful for certain short/long pairs where the audio is only in one or the other)
 - Generating an intro video for use with Project Outfox's SoundWaves theme
 - and more...

# How to build and use

StepCraft can be built using Maven and run on the command-line as a JAR. When running you will have to pass the song ID(s) of songs to generate, or "all" for the entire library.

It has been developed using Java 21 and Kotlin 2.1.0.

## Directory structure

The following directory structure is required for normal operation:

 - `~/.stepcraft`
   - `cache` directory: stores simfiles, packs and videos which have been downloaded, so you don't have to download each time
   - `download-logs` directory: stores download logs for HTTP downloads
   - `global.properties` file: text file with key=value pairs for program config

StepCraft will also create a `~/.stepcraft/workspace` directory during its run, with intermediate temporary files that are deleted at the end of the run.

## global.properties

The following config values are supported:

 - `SONGS_OUTPUT_DIR`: Path to your songs output directory. Mandatory. Should be an empty directory. After running, you can copy songs/groups into your `$OUTFOX_ROOT/Songs" directory
 - `LIBRARY_CONFIG_PATH`: Path to your `library-config.json`. Mandatory
 - `INTRO_VIDEOS_OUTPUT_DIR`: Path to your intro videos output directory. Mandatory if your library config has any intro videos. Should be an empty directory. After running, you can copy the contents to your `$OUTFOX_ROOT/Appearance/Themes/_fallback/BGAnimations/ScreenInit overlay` directory
 - `STOCK_VIDEO_DIR`: Path to where your local stock videos are stored. Mandatory if your library config has any stock videos. Under this directory, you can have directories for each pack (such as `itg2` for In The Groove 2, or `beware`, etc). The directories will contain the videos. You can use the `stockVideoDependencies` section of the library config to provide info to users on where to download stock videos
 - `FFMPEG_PATH`: Path to the `ffmpeg` executable. If not specified, StepCraft will assume `ffmpeg` is on your PATH. Not used if you didn't override any videos
 - `YTDLP_PATH`: Path to the `yt-dlp` executable. If not specified, StepCraft will assume `yt-dlp` is on your PATH. Not used if you didn't override any videos

## library-config.json

This README does not currently contain full documentation for how to create your library-config.json, but see here for an example of mine, which uses almost all the features of StepCraft: https://github.com/retakesuramar/library-config-json/blob/main/library-config.json
