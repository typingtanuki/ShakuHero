package com.shaku.hero.data

data class PerformanceTake(
  val songId: String,
  val sampleRate: Int,
  val startNoteIndex: Int,
  val startNoteProgress: Float,
  val samples: ShortArray,
) {
  val durationMs: Long
    get() = samples.size * 1000L / sampleRate
}

internal fun String.encodePerformanceTakeFileName(): String {
  val bytes = encodeToByteArray()
  require(bytes.isNotEmpty() && bytes.size <= 512)
  val hex = "0123456789abcdef"
  return buildString(bytes.size * 2) {
    for (byte in bytes) {
      val value = byte.toInt() and 0xff
      append(hex[value ushr 4])
      append(hex[value and 0x0f])
    }
  }
}

interface PerformanceTakeStorage {
  fun load(songId: String): PerformanceTake?

  fun save(take: PerformanceTake)

  fun delete(songId: String)
}
