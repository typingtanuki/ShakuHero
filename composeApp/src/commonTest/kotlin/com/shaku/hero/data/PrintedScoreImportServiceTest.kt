package com.shaku.hero.data

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull

class PrintedScoreImportServiceTest {
  @Test
  fun importsVerticalKinkoTextAndRetainsTheOriginalImage() {
    val imageBytes = byteArrayOf(1, 2, 3, 4)
    val images = mutableMapOf<String, ByteArray>()
    val service =
      PrintedScoreImportService(
        ocr =
          PrintedScoreOcr {
            listOf(
              RecognizedScoreText("ツ", 0.84f, left = 10, top = 0, width = 20, height = 20),
              RecognizedScoreText("ロ", 0.91f, left = 80, top = 0, width = 20, height = 20),
            )
          },
        imageStorage =
          object : ScoreImageStorage {
            override fun save(
              imageId: String,
              imageBytes: ByteArray,
            ) {
              images[imageId] = imageBytes.copyOf()
            }

            override fun load(imageId: String): ByteArray? = images[imageId]

            override fun delete(imageId: String) {
              images.remove(imageId)
            }
          },
      )

    val result = service.import(imageBytes, "practice-score.png")

    assertEquals("practice-score", result.song.title)
    assertEquals(listOf(ShakuhachiNote.RO, ShakuhachiNote.TSU), result.song.notes.map { it.note })
    assertEquals("ロツ", result.draft.notationText)
    assertContentEquals(imageBytes, images[assertNotNull(result.song.sourceScoreImageRef)])
  }

  @Test
  fun refusesToCreateSongWhenNoSupportedNotesAreRecognized() {
    val images = mutableMapOf<String, ByteArray>()
    val service =
      PrintedScoreImportService(
        ocr = PrintedScoreOcr { listOf(RecognizedScoreText("漢", 0.95f, 0, 0, 12, 12)) },
        imageStorage =
          object : ScoreImageStorage {
            override fun save(
              imageId: String,
              imageBytes: ByteArray,
            ) {
              images[imageId] = imageBytes
            }

            override fun load(imageId: String): ByteArray? = images[imageId]

            override fun delete(imageId: String) {
              images.remove(imageId)
            }
          },
      )

    assertFailsWith<IllegalArgumentException> { service.import(byteArrayOf(1), "unsupported.png") }
    assertEquals(emptyMap(), images)
  }
}
