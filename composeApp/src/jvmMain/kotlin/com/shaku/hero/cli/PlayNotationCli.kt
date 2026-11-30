package com.shaku.hero.cli

import com.shaku.hero.audio.ShakuhachiSoundModelTonePlayerJvm
import com.shaku.hero.audio.TonePlayer
import com.shaku.hero.audio.TonePlayerJvm
import com.shaku.hero.data.ShakuhachiLength
import com.shaku.hero.data.ShakuhachiSong
import com.shaku.hero.data.SongNotationParser
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import java.io.File
import kotlin.system.exitProcess

object PlayNotationCli {
  private const val USAGE = "Usage: play-notation <notation-file> [--length <shaku>] [--realistic]"

  @JvmStatic
  fun main(args: Array<String>) {
    exitProcess(run(args))
  }

  internal fun run(
    args: Array<String>,
    tonePlayerFactory: (Boolean) -> TonePlayer = ::createTonePlayer,
  ): Int {
    if (args.any { it == "--help" || it == "-h" }) {
      println(
        "$USAGE\nFlute length uses the song recommendation, or 1.8 when absent; --length overrides it.\n" +
          "--realistic uses the shakuhachi sound model.",
      )
      return 0
    }

    var notationPath: String? = null
    var length: ShakuhachiLength? = null
    var realistic = false
    var index = 0
    while (index < args.size) {
      when (val argument = args[index]) {
        "--length" -> {
          val value = args.getOrNull(index + 1)
          if (value == null) return printUsage("Missing value for --length.")
          length = parseLength(value) ?: return printUsage("Unsupported shakuhachi length: $value")
          index += 2
        }

        "--realistic" -> {
          realistic = true
          index++
        }

        else -> {
          if (argument.startsWith('-')) return printUsage("Unknown option: $argument")
          if (notationPath != null) return printUsage("Unexpected argument: $argument")
          notationPath = argument
          index++
        }
      }
    }

    val sourcePath = notationPath ?: return printUsage("Missing notation file path.")
    val song =
      try {
        SongNotationParser.parseSongText(File(sourcePath).readText())
      } catch (exception: Exception) {
        System.err.println("Failed to read notation: ${exception.message}")
        return 1
      }

    val selectedLength = playbackLength(song, length)
    println("Playing ${song.title} on a ${selectedLength.value} shakuhachi${if (realistic) " with the realistic sound model" else ""}.")
    val tonePlayer = tonePlayerFactory(realistic)
    return try {
      runBlocking {
        NotationSongPlayer.play(song, selectedLength, tonePlayer)
        awaitAudioOutput(tonePlayer.getLatencyMs())
      }
      0
    } catch (exception: Exception) {
      System.err.println("Playback failed: ${exception.message}")
      1
    } finally {
      tonePlayer.release()
    }
  }

  internal fun playbackLength(
    song: ShakuhachiSong,
    explicitLength: ShakuhachiLength?,
  ): ShakuhachiLength = explicitLength ?: song.recommendedLength ?: ShakuhachiLength.L_1_8

  internal fun createTonePlayer(realistic: Boolean): TonePlayer =
    when (realistic) {
      true -> ShakuhachiSoundModelTonePlayerJvm()
      false -> TonePlayerJvm()
    }

  private fun parseLength(value: String): ShakuhachiLength? {
    val numericLength = value.toFloatOrNull()
    return ShakuhachiLength.entries.firstOrNull { length ->
      length.name.equals(value, ignoreCase = true) || length.value == numericLength
    }
  }

  private fun printUsage(error: String): Int {
    System.err.println(error)
    System.err.println(USAGE)
    return 1
  }
}

internal suspend fun awaitAudioOutput(latencyMs: Long) {
  if (latencyMs > 0L) delay(latencyMs)
}
