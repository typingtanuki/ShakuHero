package com.shaku.hero.data

class PrintedScoreImportService(
  private val ocr: PrintedScoreOcr,
  private val imageStorage: ScoreImageStorage,
) {
  fun import(
    imageBytes: ByteArray,
    displayName: String,
  ): PrintedScoreImportResult {
    require(imageBytes.isNotEmpty()) { "The selected score image is empty." }
    val draft = PrintedScoreNotationParser.parseKinkoVertical(ocr.recognize(imageBytes))
    require(draft.candidates.isNotEmpty()) { "No Kinko-kana notes were recognized. Try a clear, upright score image." }

    val imageId = newSavedSongId()
    imageStorage.save(imageId, imageBytes)
    val title = displayName.substringBeforeLast('.').trim().ifBlank { "Imported score" }
    val song =
      ShakuhachiSong(
        id = "score_$imageId",
        title = title,
        notes = draft.candidates.map { candidate -> candidate.note },
        sourceScoreImageRef = imageId,
      )
    return PrintedScoreImportResult(song, draft)
  }

  fun deleteSourceImage(imageId: String) = imageStorage.delete(imageId)
}

data class PrintedScoreImportResult(
  val song: ShakuhachiSong,
  val draft: PrintedScoreDraft,
)
