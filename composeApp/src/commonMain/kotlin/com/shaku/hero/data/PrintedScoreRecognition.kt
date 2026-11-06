package com.shaku.hero.data

import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlin.math.abs

fun interface PrintedScoreOcr {
  fun recognize(imageBytes: ByteArray): List<RecognizedScoreText>
}

data class RecognizedScoreText(
  val text: String,
  val confidence: Float,
  val left: Int,
  val top: Int,
  val width: Int,
  val height: Int,
)

data class ScoreNoteCandidate(
  val note: ShakuhachiNoteWithRegister,
  val confidence: Float,
  val sourceText: String,
)

data class PrintedScoreDraft(
  val notationText: String,
  val candidates: List<ScoreNoteCandidate>,
  val unrecognizedText: List<String>,
  val audioNotes: List<ShakuhachiNoteWithRegister> = emptyList(),
  val audioAlignment: List<ScoreAudioAlignment> = emptyList(),
) {
  val requiresReview: Boolean get() = candidates.any { it.confidence < REVIEW_CONFIDENCE_THRESHOLD } || unrecognizedText.isNotEmpty()

  companion object {
    const val REVIEW_CONFIDENCE_THRESHOLD = 0.75f
  }
}

object PrintedScoreNotationParser {
  fun parseKinkoVertical(words: List<RecognizedScoreText>): PrintedScoreDraft {
    val columns = mutableListOf<MutableList<RecognizedScoreText>>()
    words
      .filter { it.text.isNotBlank() }
      .sortedByDescending { symbol -> symbol.left + symbol.width / 2 }
      .forEach { symbol ->
        val column = columns.lastOrNull()
        val center = symbol.left + symbol.width / 2.0
        val columnCenter = column?.map { item -> item.left + item.width / 2.0 }?.average()
        val averageWidth = column?.map { item -> item.width.toDouble() }?.average() ?: symbol.width.toDouble()
        val tolerance = maxOf(8.0, (averageWidth + symbol.width) / 2.0)
        if (column == null || abs(center - (columnCenter ?: center)) > tolerance) {
          columns += mutableListOf(symbol)
        } else {
          column += symbol
        }
      }

    val orderedSymbols = columns.flatMap { column -> column.sortedBy { symbol -> symbol.top } }
    val notation = StringBuilder()
    val parseableNotation = StringBuilder()
    val pendingSource = StringBuilder()
    val candidates = mutableListOf<ScoreNoteCandidate>()
    val unrecognized = mutableListOf<String>()
    var pendingConfidence = 1f

    for (symbol in orderedSymbols) {
      val text = symbol.text.filterNot(Char::isWhitespace)
      if (text.isEmpty()) continue
      notation.append(text)
      val previousParseableLength = parseableNotation.length
      parseableNotation.append(normalizeKinkoOcrSymbol(text))
      val parsedResult =
        runCatching { SongNotationParser.parseNotation(parseableNotation.toString(), NoteGlyphSet.KINKO_KANA).second }
      if (parsedResult.isFailure) {
        parseableNotation.setLength(previousParseableLength)
        unrecognized += text
        continue
      }
      pendingSource.append(text)
      pendingConfidence = minOf(pendingConfidence, symbol.confidence.coerceIn(0f, 1f))
      val parsed = parsedResult.getOrThrow()

      val existingCount = minOf(candidates.size, parsed.size)
      for (index in 0 until existingCount) {
        if (candidates[index].note != parsed[index]) {
          candidates[index] =
            candidates[index].copy(
              note = parsed[index],
              confidence = minOf(candidates[index].confidence, pendingConfidence),
              sourceText = candidates[index].sourceText + pendingSource,
            )
        }
      }
      if (parsed.size > candidates.size) {
        for (index in candidates.size until parsed.size) {
          candidates += ScoreNoteCandidate(parsed[index], pendingConfidence, pendingSource.toString())
        }
        pendingSource.clear()
        pendingConfidence = 1f
      }
    }

    val notationText = notation.toString()
    if (candidates.isEmpty() && unrecognized.isEmpty()) unrecognized += orderedSymbols.map { symbol -> symbol.text }
    return PrintedScoreDraft(
      notationText = notationText,
      candidates = candidates,
      unrecognizedText = unrecognized,
    )
  }

  private fun normalizeKinkoOcrSymbol(text: String): String =
    when (text) {
      "ヘ", "へ" -> "チメ"
      "ウ", "ゥ", "ウ大メ" -> "ツ大メ"
      "ハ" -> "レメ"
      "ラ" -> "ヒメ"
      "エ" -> "レメ"
      "五" -> "ロ"
      else -> text
    }
}
