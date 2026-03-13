package com.shaku.hero.data

/**
 * Utility functions for cleaning and formatting names.
 */
object NameUtils {
  /**
   * Cleans a name by splitting on common delimiters and title-casing words.
   * Handles camelCase by splitting it into separate words.
   * Fully uppercase names are treated similarly to lowercase (converted to Title Case).
   */
  fun cleanName(name: String?): String? {
    if (name.isNullOrBlank()) {
      return null
    }

    val cleaned =
      name
        .split(Regex("[- _\\t]"))
        .filter { it.isNotEmpty() }
        .joinToString(" ") { word ->
          word
            .replace(Regex("([a-z])([A-Z])"), "$1 $2")
            .split(" ")
            .filter { it.isNotEmpty() }
            .joinToString(" ") { it.lowercase().replaceFirstChar { char -> char.uppercase() } }
        }
    return cleaned.trim().takeIf { it.isNotEmpty() }
  }

  /**
   * Formats a track name by combining instrument and track names.
   * Filters out the song name if it's already present.
   */
  fun formatTrackName(
    instrumentName: String?,
    trackName: String?,
    songName: String,
  ): String {
    val instrument = cleanName(instrumentName)
    val cleanedTrackName = cleanName(trackName)

    return listOf(instrument, cleanedTrackName)
      .filter { !it.isNullOrBlank() }
      .distinct()
      .filter { it?.lowercase() != songName.lowercase() }
      .joinToString(separator = " - ")
  }
}
