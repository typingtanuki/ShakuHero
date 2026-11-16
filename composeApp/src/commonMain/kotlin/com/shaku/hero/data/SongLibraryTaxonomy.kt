package com.shaku.hero.data

internal enum class SongFilterCategory(
  val label: String,
) {
  FOLK_SONGS("Folk songs"),
  MODERN("Modern"),
  CHIKUHO("Chikuho"),
  KINKO("Kinko"),
  MYOAN("Myoan"),
  TOZAN("Tozan"),
  OTHER("Other"),
}

internal data class SongLibraryMetadata(
  val school: String?,
  val catalog: String?,
)

internal object SongLibraryTaxonomy {
  const val FOLK_SONGS_CATALOG = "Folk songs"
  const val MODERN_CATALOG = "Modern"
  const val SHAKUHACHI_CATALOG = "Shakuhachi"

  fun normalizeMetadata(
    school: String?,
    catalog: String?,
    artist: String? = null,
    century: String? = null,
  ): SongLibraryMetadata {
    if (isMinyo(school) || isMinyo(catalog) || isMinyo(artist)) {
      return SongLibraryMetadata(school = null, catalog = FOLK_SONGS_CATALOG)
    }
    val catalogValue = catalog?.trim()?.takeIf { it.isNotEmpty() }
    val schoolValue = school?.trim()?.takeIf { it.isNotEmpty() } ?: catalogValue?.let(::schoolFromCatalog)
    val normalizedCatalogValue =
      catalogValue?.let { value ->
        if (isFolkCatalog(value) || isTraditionalPopularCollection(value, artist, century)) {
          FOLK_SONGS_CATALOG
        } else {
          normalizedCatalog(value)
        }
      }
    return SongLibraryMetadata(school = schoolValue, catalog = normalizedCatalogValue)
  }

  fun normalizeSongMetadata(song: ShakuhachiSong): ShakuhachiSong {
    val metadata = normalizeMetadata(song.school, song.catalog, song.artist, song.century)
    return song.copy(school = metadata.school, catalog = metadata.catalog)
  }

  fun category(
    school: String?,
    catalog: String?,
    artist: String? = null,
    century: String? = null,
  ): SongFilterCategory {
    val metadata = normalizeMetadata(school, catalog, artist, century)
    return when (metadata.catalog) {
      FOLK_SONGS_CATALOG -> SongFilterCategory.FOLK_SONGS
      MODERN_CATALOG -> SongFilterCategory.MODERN
      else -> schoolCategory(metadata.school) ?: SongFilterCategory.OTHER
    }
  }

  fun listLabel(
    school: String?,
    catalog: String?,
    artist: String? = null,
    century: String? = null,
  ): String? {
    val metadata = normalizeMetadata(school, catalog, artist, century)
    return metadata.school ?: metadata.catalog
  }

  fun schoolFromCatalog(catalog: String): String? {
    val value = catalog.trim()
    if (isMinyo(value) || isFolkCatalog(value) || isModernCatalog(value)) return null
    val school = value.substringBefore(" Honkyoku", missingDelimiterValue = value).trim()
    return school.takeIf { schoolCategory(it) != null }
  }

  private fun normalizedCatalog(value: String): String =
    when {
      isMinyo(value) || isFolkCatalog(value) -> FOLK_SONGS_CATALOG
      isModernCatalog(value) -> MODERN_CATALOG
      else -> SHAKUHACHI_CATALOG
    }

  private fun schoolCategory(value: String?): SongFilterCategory? {
    val normalized = normalizedLabel(value)
    return when {
      normalized.startsWith("chikuho") -> SongFilterCategory.CHIKUHO
      normalized.startsWith("kinko") -> SongFilterCategory.KINKO
      normalized.startsWith("myoan") -> SongFilterCategory.MYOAN
      normalized.startsWith("tozan") -> SongFilterCategory.TOZAN
      else -> null
    }
  }

  private fun isTraditionalPopularCollection(
    catalog: String,
    artist: String?,
    century: String?,
  ): Boolean {
    if (!normalizedLabel(catalog).contains("japanesepopularmusic")) return false
    val normalizedArtist = normalizedLabel(artist)
    val traditionalAttribution = normalizedArtist.contains("traditional") || normalizedArtist.contains("anonymous")
    val historicalPeriod = normalizedLabel(century).contains("19th") || normalizedLabel(century).contains("edo")
    return traditionalAttribution || (artist.isNullOrBlank() && historicalPeriod)
  }

  private fun isMinyo(value: String?): Boolean = normalizedLabel(value).contains("minyo")

  private fun isFolkCatalog(value: String?): Boolean = normalizedLabel(value).startsWith("folk")

  private fun isModernCatalog(value: String?): Boolean {
    val normalized = normalizedLabel(value)
    return normalized.startsWith("modern") || normalized.contains("japanesepopularmusic")
  }

  private fun normalizedLabel(value: String?): String =
    value
      .orEmpty()
      .lowercase()
      .replace("ō", "o")
      .replace("ū", "u")
      .replace("’", "'")
      .filter { character -> character.isLetterOrDigit() }
}
