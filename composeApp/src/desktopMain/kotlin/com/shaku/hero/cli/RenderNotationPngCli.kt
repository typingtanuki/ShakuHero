package com.shaku.hero.cli

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.InternalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.scene.CanvasLayersComposeScene
import androidx.compose.ui.scene.ComposeScene
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.SongNotationParser
import com.shaku.hero.data.notation.DurationMarkup
import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.ShakuhachiNotation
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import com.shaku.hero.ui.components.CardType
import com.shaku.hero.ui.components.NotationScale
import com.shaku.hero.ui.components.NoteColumnCard
import com.shaku.hero.ui.theme.ShakuHeroTheme
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.system.exitProcess

object RenderNotationPngCli {
  private const val USAGE = "Usage: render-notation-png <notation-file> <pattern> [--output <png-file>]"
  private const val NOTES_PER_COLUMN = 12
  private const val COLUMNS_PER_ROW = 18
  private const val CARD_WIDTH = 48
  private const val CARD_HEIGHT = 60
  private const val CARD_GAP = 8
  private const val OUTER_PADDING = 16

  @JvmStatic
  fun main(args: Array<String>) {
    exitProcess(run(args))
  }

  internal fun run(args: Array<String>): Int {
    if (args.any { it == "--help" || it == "-h" }) {
      println("$USAGE\nPatterns: Kinko, KSK, Chikuho, Tozan, Myoan, MyoanNumbers, Western.")
      println("By default, writes <notation-file>-<pattern>.png next to the notation file.")
      return 0
    }

    if (args.size < 2) return printUsage("A notation file and pattern name are required.")
    val notationPath = args[0]
    val patternName = args[1]
    var outputPath: String? = null
    var index = 2
    while (index < args.size) {
      when (args[index]) {
        "--output" -> {
          outputPath = args.getOrNull(index + 1)
            ?: return printUsage("Missing value for --output.")
          index += 2
        }

        else -> return printUsage("Unknown option or argument: ${args[index]}")
      }
    }

    val preset =
      parsePattern(patternName)
        ?: return printUsage("Unsupported pattern: $patternName")
    val inputFile = File(notationPath)
    val song =
      try {
        SongNotationParser.parseSongText(inputFile.readText())
      } catch (exception: Exception) {
        System.err.println("Failed to read notation: ${exception.message}")
        return 1
      }
    if (song.notes.isEmpty()) {
      System.err.println("Notation file contains no notes.")
      return 1
    }

    val outputFile =
      outputPath?.let(::File)
        ?: File(
          inputFile.absoluteFile.parentFile,
          "${inputFile.nameWithoutExtension}-${patternFileName(patternName)}.png",
        )
    return try {
      outputFile.absoluteFile.parentFile?.mkdirs()
      render(song.notes, preset, outputFile)
      println("Wrote ${outputFile.absolutePath}")
      0
    } catch (exception: Exception) {
      System.err.println("Failed to render notation: ${exception.message}")
      1
    }
  }

  private fun parsePattern(name: String): NotationPreset? =
    when (name.lowercase().replace("-", "").replace("_", "")) {
      "kinko", "kinkoryu" -> NotationPreset.Kinko
      "ksk" -> NotationPreset.Ksk
      "chikuho", "chikuhoryu" -> NotationPreset.Chikuho
      "tozan", "tozanryu" -> NotationPreset.Tozan
      "myoan", "myoanryu" -> NotationPreset.Myoan
      "myoannumbers" -> NotationPreset.MyoanNumbers
      "western" -> NotationPreset.Western
      else -> null
    }

  private fun patternFileName(name: String): String = name.lowercase().replace(Regex("[^a-z0-9]+"), "-").trim('-')

  private fun printUsage(error: String): Int {
    System.err.println(error)
    System.err.println(USAGE)
    return 1
  }

  @OptIn(InternalComposeUiApi::class)
  private fun render(
    notes: List<ShakuhachiNoteWithRegister>,
    preset: NotationPreset,
    outputFile: File,
  ) {
    val settings = preset.toSettings()
    val notation = ShakuhachiNotation(settings)
    val rows = notes.chunked(NOTES_PER_COLUMN).chunked(COLUMNS_PER_ROW)
    val noteStartDurations = IntArray(notes.size)
    var totalDuration = 0
    notes.forEachIndexed { index, note ->
      noteStartDurations[index] = totalDuration
      totalDuration += note.noteDuration
    }
    val canvasWidth = OUTER_PADDING * 2 + rows.first().size * (CARD_WIDTH + CARD_GAP)
    val canvasHeight =
      OUTER_PADDING * 2 +
        rows.sumOf { row -> row.maxOf { column -> column.size } * CARD_HEIGHT } +
        (rows.size - 1) * CARD_GAP
    val bitmap = ImageBitmap(canvasWidth, canvasHeight)
    val scene = createScene(canvasWidth, canvasHeight)
    try {
      scene.setContent {
        ShakuHeroTheme(darkTheme = false) {
          NotationScale(settings) {
            Box(Modifier.fillMaxSize().background(Color.White)) {
              CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                Column(
                  modifier = Modifier.padding(OUTER_PADDING.dp),
                  verticalArrangement = Arrangement.spacedBy(CARD_GAP.dp),
                ) {
                  rows.forEachIndexed { rowIndex, row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(CARD_GAP.dp)) {
                      row.forEachIndexed { columnIndex, column ->
                        Column(verticalArrangement = Arrangement.spacedBy(0.dp)) {
                          column.forEachIndexed { noteIndex, note ->
                            val indexInSong =
                              (rowIndex * COLUMNS_PER_ROW + columnIndex) * NOTES_PER_COLUMN + noteIndex
                            val previousNote = notes.getOrNull(indexInSong - 1)
                            val durationMarkup =
                              if (note.note == ShakuhachiNote.PHRASE_END) {
                                DurationMarkup()
                              } else {
                                notation.getNoteDurationMarkup(
                                  note.note,
                                  note.noteDuration,
                                  noteStartDurations[indexInSong],
                                  note.tremoloAmplitude > 0f,
                                )
                              }
                            val type =
                              when (note.note) {
                                ShakuhachiNote.REST -> CardType.PAUSE
                                ShakuhachiNote.PHRASE_END -> CardType.PHRASE_END
                                else -> CardType.NOTE
                              }
                            NoteColumnCard(
                              modifier = Modifier.width(CARD_WIDTH.dp).height(CARD_HEIGHT.dp),
                              type = type,
                              note = note,
                              duration = note.noteDuration,
                              showRegister =
                                type == CardType.NOTE &&
                                  (previousNote == null || previousNote.register != note.register),
                              isCurrent = false,
                              isPlayed = false,
                              isRepeat =
                                type == CardType.NOTE &&
                                  previousNote?.note == note.note &&
                                  previousNote.register == note.register &&
                                  notation.useRepeatGlyph(),
                              markup = durationMarkup,
                              notation = notation,
                            )
                          }
                        }
                      }
                    }
                  }
                }
              }
            }
          }
        }
      }
      scene.render(Canvas(bitmap), System.nanoTime())
      writeBitmap(bitmap, outputFile)
    } finally {
      scene.close()
    }
  }

  @OptIn(InternalComposeUiApi::class)
  private fun createScene(
    width: Int,
    height: Int,
  ): ComposeScene =
    CanvasLayersComposeScene(
      layoutDirection = LayoutDirection.Ltr,
      size = IntSize(width, height),
    )

  private fun writeBitmap(
    bitmap: ImageBitmap,
    outputFile: File,
  ) {
    val pixels = IntArray(bitmap.width * bitmap.height)
    bitmap.readPixels(pixels)
    val image = BufferedImage(bitmap.width, bitmap.height, BufferedImage.TYPE_INT_ARGB)
    image.setRGB(0, 0, bitmap.width, bitmap.height, pixels, 0, bitmap.width)
    check(ImageIO.write(image, "png", outputFile)) { "No PNG image writer is available." }
  }
}
