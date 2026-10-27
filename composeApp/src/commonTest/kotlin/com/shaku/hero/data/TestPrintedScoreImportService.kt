package com.shaku.hero.data

internal fun testPrintedScoreImportService(): PrintedScoreImportService =
  PrintedScoreImportService(
    ocr = PrintedScoreOcr { emptyList() },
    imageStorage =
      object : ScoreImageStorage {
        override fun save(
          imageId: String,
          imageBytes: ByteArray,
        ) = Unit

        override fun load(imageId: String): ByteArray? = null

        override fun delete(imageId: String) = Unit
      },
  )
