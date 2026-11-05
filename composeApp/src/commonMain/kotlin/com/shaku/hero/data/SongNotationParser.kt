package com.shaku.hero.data

import com.shaku.hero.data.notation.NoteGlyphSet
import com.shaku.hero.data.notation.RegisterGlyphSet
import com.shaku.hero.data.notation.ShakuhachiNoteNotationConverter
import com.shaku.hero.data.notation.ShakuhachiRegisterNotationConverter
import com.shaku.hero.data.notation.isMyoan
import com.shaku.hero.data.shaku.ShakuhachiNoteWithRegister
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.abs

/**
 * Metadata values supported by a notation front matter header.
 */
data class SongNotationMetadata(
  val school: String? = null,
  val englishTitle: String? = null,
  val japaneseTitle: String? = null,
  val history: String? = null,
  val catalog: String? = null,
  val century: String? = null,
  val artist: String? = null,
) {
  internal fun hasValues(): Boolean =
    !school.isNullOrBlank() ||
      !englishTitle.isNullOrBlank() ||
      !japaneseTitle.isNullOrBlank() ||
      !history.isNullOrBlank() ||
      !catalog.isNullOrBlank() ||
      !century.isNullOrBlank() ||
      !artist.isNullOrBlank()

  internal fun withFallback(fallback: SongNotationMetadata): SongNotationMetadata =
    SongNotationMetadata(
      school = school ?: fallback.school,
      englishTitle = englishTitle ?: fallback.englishTitle,
      japaneseTitle = japaneseTitle ?: fallback.japaneseTitle,
      history = history ?: fallback.history,
      catalog = catalog ?: fallback.catalog,
      century = century ?: fallback.century,
      artist = artist ?: fallback.artist,
    )

  companion object {
    fun fromSong(song: ShakuhachiSong): SongNotationMetadata =
      SongNotationMetadata(
        school = song.school,
        englishTitle = song.title,
        japaneseTitle = song.japaneseTitle,
        history = song.history,
        catalog = song.catalog,
        century = song.century,
        artist = song.artist,
      )
  }
}

/**
 * Utility for parsing song notation
 */
object SongNotationParser {
  private const val LOSSLESS_TEXT_HEADER = "@ShakuHeroSong/1"
  private val losslessJson = Json { encodeDefaults = true }

  fun toSongText(
    song: ShakuhachiSong,
    glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA,
  ): String {
    val notation =
      toNotationString(
        song.notes,
        song.title,
        glyphSet,
        metadata = SongNotationMetadata.fromSong(song),
      )
    return "$LOSSLESS_TEXT_HEADER\n${losslessJson.encodeToString(song)}\n$notation"
  }

  fun parseSongText(
    text: String,
    glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA,
  ): ShakuhachiSong {
    if (text.startsWith("$LOSSLESS_TEXT_HEADER\n")) {
      val json = text.substringAfter('\n').substringBefore('\n')
      return losslessJson.decodeFromString(json)
    }
    val parsedText = parseMetadataHeader(text)
    val parsed = parseNotation(parsedText.notation, glyphSet)
    require(parsed.second.isNotEmpty()) { "No valid notes found in the input string." }
    val metadata = parsedText.metadata
    return ShakuhachiSong(
      id = "imported_${System.currentTimeMillis()}",
      title = metadata?.englishTitle?.takeIf { it.isNotBlank() } ?: parsed.first ?: "Imported Song",
      notes = parsed.second,
      difficulty = MidiShakuConverter.computeSongComplexity(parsed.second),
      japaneseTitle = metadata?.japaneseTitle,
      school = metadata?.school,
      history = metadata?.history,
      catalog = metadata?.catalog,
      century = metadata?.century,
      artist = metadata?.artist,
    )
  }

  private data class ParsedNotationText(
    val metadata: SongNotationMetadata?,
    val notation: String,
  )

  private fun parseMetadataHeader(text: String): ParsedNotationText {
    if (text.substringBefore('\n').removeSuffix("\r") != "---") {
      return ParsedNotationText(metadata = null, notation = text)
    }
    val lines = text.split('\n')
    val closingDelimiterIndex =
      lines.indices.firstOrNull { index -> index > 0 && lines[index].removeSuffix("\r") == "---" } ?: -1
    require(closingDelimiterIndex >= 0) { "Metadata header is missing its closing --- delimiter." }

    var school: String? = null
    var englishTitle: String? = null
    var japaneseTitle: String? = null
    var history: String? = null
    var catalog: String? = null
    var century: String? = null
    var artist: String? = null
    for (index in 1 until closingDelimiterIndex) {
      val line = lines[index].removeSuffix("\r")
      if (line.isBlank()) continue
      val separatorIndex = line.indexOf(':')
      require(separatorIndex > 0) { "Invalid notation metadata line: $line" }
      val key = line.substring(0, separatorIndex).trim().lowercase()
      val rawValue = line.substring(separatorIndex + 1).trim()
      when (key) {
        "school" -> school = decodeMetadataValue(rawValue)
        "song (english)" -> englishTitle = decodeMetadataValue(rawValue)
        "song (japanese)" -> japaneseTitle = decodeMetadataValue(rawValue)
        "history" -> history = decodeMetadataValue(rawValue)
        "catalog" -> catalog = decodeMetadataValue(rawValue)
        "century" -> century = decodeMetadataValue(rawValue)
        "artist / composer" -> artist = decodeMetadataValue(rawValue)
      }
    }
    return ParsedNotationText(
      metadata =
        SongNotationMetadata(
          school = school,
          englishTitle = englishTitle,
          japaneseTitle = japaneseTitle,
          history = history,
          catalog = catalog,
          century = century,
          artist = artist,
        ),
      notation = lines.drop(closingDelimiterIndex + 1).joinToString("\n"),
    )
  }

  private fun decodeMetadataValue(rawValue: String): String =
    if (rawValue.startsWith('"')) {
      losslessJson.decodeFromString(rawValue)
    } else {
      rawValue
    }

  /**
   * Parse song notation into individual notes
   * Handles register changes using 乙(otsu), 甲(kan), 大甲(daikan) characters as stateful prefixes.
   * Supports compound notes like リメ, ロメ, リ大メ, etc.
   * Supports duration suffixes: |, ||, -, --, ~
   * Supports 0 as a pause (rest).
   * Supports / as a phrase separator.
   * Supports song name at the beginning within [square brackets].
   * Supports " before a note to mark it as mura-iki (breathier sound).
   */
  fun parseNotation(
    notation: String,
    glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA,
  ): Pair<String?, List<ShakuhachiNoteWithRegister>> {
    if (notation.isBlank()) return Pair(null, emptyList())
    val notePatterns = ShakuhachiNoteNotationConverter.getPatterns(glyphSet)

    // Extract song name if present at the beginning within [square brackets]
    var songName: String? = null
    var notationToParse = parseMetadataHeader(notation).notation

    if (notationToParse.startsWith('[')) {
      val endBracketIndex = notationToParse.indexOf(']')
      if (endBracketIndex > 0) {
        songName = notationToParse.substring(1, endBracketIndex).trim()
        notationToParse = notationToParse.substring(endBracketIndex + 1).trim()
      }
    }

    val notes = mutableListOf<ShakuhachiNoteWithRegister>()
    var i = 0
    var activeRegister = ShakuhachiRegister.OTSU

    while (i < notationToParse.length) {
      if (notationToParse[i].isWhitespace()) {
        i++
        continue
      }

      if (glyphSet.isMyoan() && notationToParse.startsWith("||", i)) {
        notes.add(
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.PHRASE_END,
            register = activeRegister,
            noteDuration = 0,
            myoanDoubleBarEnd = true,
          ),
        )
        i += 2
        continue
      }

      if ((glyphSet == NoteGlyphSet.KINKO_KANA || glyphSet == NoteGlyphSet.KSK_KANA || glyphSet == NoteGlyphSet.KINKO_ROMAJI) &&
        notationToParse[i] == '々'
      ) {
        val previous = notes.lastOrNull()
        require(previous != null && previous.note != ShakuhachiNote.REST && previous.note != ShakuhachiNote.PHRASE_END) {
          "Repeat marker must follow a note"
        }
        var volumeFadeCount = 0
        i++
        while (i < notationToParse.length && notationToParse[i] == 'v') {
          volumeFadeCount++
          i++
        }
        require(volumeFadeCount <= 4) { "Volume fade may contain at most four v markers" }
        notes.add(
          previous.copy(
            repeatArticulation = true,
            volumeFadeCount = if (volumeFadeCount > 0) volumeFadeCount else previous.volumeFadeCount,
          ),
        )
        continue
      }

      if (glyphSet.isMyoan() && notationToParse[i] == '〇') {
        val lineEnd = notationToParse.indexOf('\n', i + 1).takeIf { it >= 0 } ?: notationToParse.length
        val isTerminal = notationToParse.substring(i + 1, lineEnd).isBlank()
        notes.add(
          ShakuhachiNoteWithRegister(
            note = if (isTerminal) ShakuhachiNote.PHRASE_END else ShakuhachiNote.REST,
            register = activeRegister,
            noteDuration = 0,
          ),
        )
        i++
        continue
      }

      if ((glyphSet == NoteGlyphSet.TOZAN_KANA || glyphSet == NoteGlyphSet.FUHOU_KANA || glyphSet.isMyoan()) &&
        notationToParse[i] == '△'
      ) {
        notes.add(
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.REST,
            register = activeRegister,
            noteDuration = 0,
            breathPause = true,
          ),
        )
        i++
        continue
      }

      if (notationToParse[i] == '/') {
        // Phrase separator
        notes.add(
          ShakuhachiNoteWithRegister(
            note = ShakuhachiNote.PHRASE_END,
            register = activeRegister,
            noteDuration = 0,
          ),
        )
        i++
        continue
      }

      // 1. Check for register marker (state change)
      val registerGlyphSet = if (glyphSet.isMyoan()) RegisterGlyphSet.MYOAN_DOTS else RegisterGlyphSet.KANJI
      val registerMatch =
        ShakuhachiRegisterNotationConverter.matchAt(notationToParse, i, registerGlyphSet)
          ?: if (glyphSet.isMyoan()) {
            ShakuhachiRegisterNotationConverter.matchAt(notationToParse, i, RegisterGlyphSet.KANJI)
          } else {
            null
          }
      if (registerMatch != null) {
        activeRegister = registerMatch.register
        i += registerMatch.length
        continue
      }

      var isRest = false
      var np: NotationPattern? = null

      // 2. Check for expression markers (△ for strong attack, " for mura-iki)
      // These can appear in any order, so we loop until we find a note or rest
      var attackStrengthValue = 1.0f
      var muraIkiValue = false
      var nayashiValue = false

      while (i < notationToParse.length) {
        when (notationToParse[i]) {
          '△' -> {
            attackStrengthValue = 1.5f // Strong attack
            i++
            // Skip whitespace after △
            while (i < notationToParse.length && notationToParse[i].isWhitespace()) {
              i++
            }
          }

          '"' -> {
            muraIkiValue = true // Breathier sound
            i++
            // Skip whitespace after "
            while (i < notationToParse.length && notationToParse[i].isWhitespace()) {
              i++
            }
          }

          '.' -> {
            if (!glyphSet.isMyoan()) break
            attackStrengthValue = 1.5f
            i++
          }

          '>' -> {
            if (glyphSet != NoteGlyphSet.TOZAN_KANA && glyphSet != NoteGlyphSet.FUHOU_KANA && !glyphSet.isMyoan()) break
            attackStrengthValue = 1.5f
            i++
          }

          '⌒' -> {
            if (glyphSet != NoteGlyphSet.TOZAN_KANA && glyphSet != NoteGlyphSet.FUHOU_KANA && !glyphSet.isMyoan()) break
            nayashiValue = true
            i++
          }

          else -> break // Not a marker, break to parse the note
        }
      }

      // 3. Parse note or '0'
      if (i >= notationToParse.length) {
        throw IllegalArgumentException("Expression marker must be followed by a note")
      }
      if (notationToParse[i] == '0') {
        isRest = true
        i++
      } else {
        np = notePatterns.find { notationToParse.startsWith(it.pattern, i) }
          ?: throw IllegalArgumentException("Invalid note symbol at index $i: '${notationToParse[i]}'")
        i += np.pattern.length
      }

      var kariValue = false
      var yuriValue = false
      var dynamicSwellValue = false
      var oshimeriValue = false
      var shadingValue = false
      var karakaraValue = false
      var korokoroValue = false
      var tamaneValue = false
      var koroValue = false
      if (glyphSet == NoteGlyphSet.TOZAN_KANA) {
        while (i < notationToParse.length) {
          when {
            notationToParse.startsWith("カリ", i) -> {
              kariValue = true
              i += 2
            }

            notationToParse[i] == 'カ' -> {
              kariValue = true
              i++
            }

            notationToParse[i] == '〰' -> {
              yuriValue = true
              i++
            }

            notationToParse[i] == '∿' -> {
              dynamicSwellValue = true
              i++
            }

            notationToParse[i] == '↓' -> {
              oshimeriValue = true
              i++
            }

            else -> break
          }
        }
      }

      if (glyphSet == NoteGlyphSet.FUHOU_KANA) {
        while (i < notationToParse.length) {
          when {
            notationToParse.startsWith("カラカラ", i) -> {
              karakaraValue = true
              i += 4
            }

            notationToParse.startsWith("コロコロ", i) -> {
              korokoroValue = true
              i += 4
            }

            notationToParse[i] == '◓' -> {
              shadingValue = true
              i++
            }

            else -> break
          }
        }
      }

      if (glyphSet.isMyoan()) {
        while (i < notationToParse.length) {
          when {
            notationToParse.startsWith("タマネ", i) -> {
              tamaneValue = true
              i += 3
            }

            notationToParse.startsWith("コロ", i) -> {
              koroValue = true
              i += 2
            }

            notationToParse.startsWith("ムライキ", i) -> {
              muraIkiValue = true
              i += 4
            }

            notationToParse[i] == '↓' -> {
              oshimeriValue = true
              i++
            }

            else -> break
          }
        }
      }

      var duration = 4
      var tremoloSuffixPresent = false

      // 3. Parse duration suffixes: |, -, ~
      while (i < notationToParse.length) {
        if (glyphSet.isMyoan() && notationToParse.startsWith("||", i)) break
        val c = notationToParse[i]
        when (c) {
          '|' -> {
            require(duration > 1) { "Duration cannot be shorter than one sixteenth note" }
            duration /= 2
            i++
          }

          '-' -> {
            duration += 4
            i++
          }

          '~' -> {
            duration += 4
            tremoloSuffixPresent = true
            i++
          }

          else -> break
        }
      }

      var volumeFadeCount = 0
      while (i < notationToParse.length && notationToParse[i] == 'v') {
        volumeFadeCount++
        i++
      }
      require(volumeFadeCount <= 4) { "Volume fade may contain at most four v markers" }
      require(!isRest || volumeFadeCount == 0) { "Rests cannot have a volume fade" }

      val noteDuration = duration
      require(np?.note != ShakuhachiNote.KSK_U || activeRegister == ShakuhachiRegister.OTSU) {
        "KSK U is only supported in Otsu"
      }

      var tremoloAmplitudeValue = 0f

      // Calculate tremolo if '~' suffix was present and it's a note (not a rest)
      if (tremoloSuffixPresent && !isRest) {
        val currentNote =
          np?.note ?: ShakuhachiNote.RO // Default to RO, though np should be non-null for non-rests
        tremoloAmplitudeValue = calculateTremoloAmplitude(currentNote, activeRegister)
      }

      val parsedNote =
        ShakuhachiNoteWithRegister(
          note = if (isRest) ShakuhachiNote.REST else (np?.note ?: ShakuhachiNote.RO),
          register = activeRegister,
          noteDuration = noteDuration,
          vibrato = 0f,
          tremoloAmplitude = tremoloAmplitudeValue,
          attackStrength = attackStrengthValue,
          releaseStrength = 0.5f,
          muraIki = muraIkiValue,
          shading = shadingValue,
          karakara = karakaraValue,
          korokoro = korokoroValue,
          tamane = tamaneValue,
          koro = koroValue,
          kari = kariValue,
          nayashi = nayashiValue,
          yuri = yuriValue,
          dynamicSwell = dynamicSwellValue,
          oshimeri = oshimeriValue,
          volumeFadeCount = volumeFadeCount,
        )
      notes.add(parsedNote)
    }

    return Pair(songName, notes)
  }

  /**
   * Convert list of notes back to notation string
   */
  fun toNotationString(
    notes: List<ShakuhachiNoteWithRegister>,
    songName: String?,
    glyphSet: NoteGlyphSet = NoteGlyphSet.KINKO_KANA,
    metadata: SongNotationMetadata? = null,
  ): String {
    val sb = StringBuilder()
    var currentRegister: ShakuhachiRegister? = null
    val exportMetadata =
      metadata?.let { value ->
        value.copy(englishTitle = value.englishTitle?.takeIf { it.isNotBlank() } ?: songName)
      }
    if (exportMetadata != null && exportMetadata.hasValues()) {
      appendMetadataHeader(sb, exportMetadata)
    } else if (!songName.isNullOrEmpty()) {
      sb.append('[').append(songName).append("] ")
    }

    for (note in notes) {
      require(note.note != ShakuhachiNote.KSK_U || glyphSet == NoteGlyphSet.KSK_KANA) {
        "KSK U can only be written in KSK notation"
      }
      if (note.note == ShakuhachiNote.PHRASE_END) {
        if (glyphSet.isMyoan()) {
          sb.append(if (note.myoanDoubleBarEnd) "||" else "〇")
        } else {
          sb.append('/')
        }
        continue
      }
      if (glyphSet.isMyoan() && note.note == ShakuhachiNote.REST && !note.breathPause) {
        sb.append('〇')
        continue
      }
      if ((glyphSet == NoteGlyphSet.TOZAN_KANA || glyphSet == NoteGlyphSet.FUHOU_KANA || glyphSet.isMyoan()) &&
        note.breathPause
      ) {
        sb.append('△')
        continue
      }

      if (note.register != currentRegister && note.note != ShakuhachiNote.REST) {
        if (glyphSet.isMyoan() && note.register == ShakuhachiRegister.OTSU) {
          if (currentRegister != null) sb.append('乙')
        } else {
          sb.append(
            ShakuhachiRegisterNotationConverter.getLabel(
              note.register,
              if (glyphSet.isMyoan()) RegisterGlyphSet.MYOAN_DOTS else RegisterGlyphSet.KANJI,
            ),
          )
        }
        currentRegister = note.register
      }

      if (note.repeatArticulation &&
        (glyphSet == NoteGlyphSet.KINKO_KANA || glyphSet == NoteGlyphSet.KSK_KANA || glyphSet == NoteGlyphSet.KINKO_ROMAJI)
      ) {
        sb.append('々')
        appendVolumeFadeSuffix(sb, notationVolumeFadeCount(note))
        continue
      }

      // Add strong attack marker (△) if attackStrength > 1.0f
      if (note.attackStrength > 1.0f && note.note != ShakuhachiNote.REST) {
        sb.append(
          if (glyphSet == NoteGlyphSet.TOZAN_KANA ||
            glyphSet == NoteGlyphSet.FUHOU_KANA ||
            glyphSet.isMyoan()
          ) {
            '>'
          } else {
            '△'
          },
        )
      }

      // Add mura-iki marker ("") if muraIki is true
      if (note.muraIki && note.note != ShakuhachiNote.REST && !glyphSet.isMyoan()) {
        sb.append('"')
      }
      if ((glyphSet == NoteGlyphSet.TOZAN_KANA || glyphSet == NoteGlyphSet.FUHOU_KANA || glyphSet.isMyoan()) &&
        note.nayashi
      ) {
        sb.append('⌒')
      }

      if (note.note != ShakuhachiNote.REST) {
        sb.append(ShakuhachiNoteNotationConverter.getLabel(note.note, glyphSet))
      } else {
        sb.append('0')
      }
      if (glyphSet == NoteGlyphSet.FUHOU_KANA) {
        if (note.shading) sb.append('◓')
        if (note.karakara) sb.append("カラカラ")
        if (note.korokoro) sb.append("コロコロ")
      }
      if (glyphSet.isMyoan()) {
        if (note.oshimeri) sb.append('↓')
        if (note.tamane) sb.append("タマネ")
        if (note.koro) sb.append("コロ")
        if (note.muraIki) sb.append("ムライキ")
      }
      if (glyphSet == NoteGlyphSet.TOZAN_KANA) {
        if (note.kari) sb.append('カ')
        if (note.yuri) sb.append('〰')
        if (note.dynamicSwell) sb.append('∿')
        if (note.oshimeri) sb.append('↓')
      }
      appendSuffixes(sb, note.noteDuration, note.tremoloAmplitude > 0f)
      if (note.note != ShakuhachiNote.REST) appendVolumeFadeSuffix(sb, notationVolumeFadeCount(note))
    }
    return sb.toString()
  }

  private fun appendMetadataHeader(
    sb: StringBuilder,
    metadata: SongNotationMetadata,
  ) {
    sb.append("---\n")
    appendMetadataField(sb, "school", metadata.school)
    appendMetadataField(sb, "song (english)", metadata.englishTitle)
    appendMetadataField(sb, "song (japanese)", metadata.japaneseTitle)
    appendMetadataField(sb, "history", metadata.history)
    appendMetadataField(sb, "Catalog", metadata.catalog)
    appendMetadataField(sb, "Century", metadata.century)
    appendMetadataField(sb, "Artist / Composer", metadata.artist)
    sb.append("---\n")
  }

  private fun appendMetadataField(
    sb: StringBuilder,
    key: String,
    value: String?,
  ) {
    if (value.isNullOrBlank()) return
    val encodedValue =
      if ('\n' in value || '\r' in value || value != value.trim()) {
        losslessJson.encodeToString(value)
      } else {
        value
      }
    sb
      .append(key)
      .append(": ")
      .append(encodedValue)
      .append('\n')
  }

  private fun appendSuffixes(
    sb: StringBuilder,
    duration: Int,
    hasTremolo: Boolean,
  ): Boolean {
    if (duration == 4 && !hasTremolo) return true
    if (duration == 0 && !hasTremolo) return true

    val tempSb = StringBuilder()
    if (duration in 1..<4) {
      if (hasTremolo) return false
      var curD = 4
      while (curD > duration && curD % 2 == 0) {
        tempSb.append('|')
        curD /= 2
      }
      if (curD == duration) {
        sb.append(tempSb)
        return true
      }
    } else if (duration > 4) {
      var curD = 4
      val char = if (hasTremolo) '~' else '-'
      while (curD < duration) {
        tempSb.append(char)
        curD += 4
      }
      if (curD == duration) {
        sb.append(tempSb)
        return true
      }
    }
    return false
  }

  private fun appendVolumeFadeSuffix(
    sb: StringBuilder,
    volumeFadeCount: Int,
  ) {
    repeat(volumeFadeCount) { sb.append('v') }
  }

  private fun notationVolumeFadeCount(note: ShakuhachiNoteWithRegister): Int {
    if (note.volumeFadeCount > 0) return note.volumeFadeCount
    if (note.noteDuration <= 0) return 0

    val expressionPoints = note.expressionCurve.filter { it.expression != null }
    if (expressionPoints.isEmpty()) return 0

    val startingExpression =
      expressionPoints.firstOrNull { it.positionInSixteenths == 0.0 }?.expression ?: note.expression
    val endingPoint = expressionPoints.last()
    val endingExpression = endingPoint.expression ?: return 0
    if (startingExpression <= 0f || endingExpression >= startingExpression) return 0

    val ratio = endingExpression / startingExpression
    val matchingFade =
      listOf(0.75f, 0.5f, 0.25f, 0f)
        .mapIndexed { index, targetRatio -> index + 1 to targetRatio }
        .minByOrNull { (_, targetRatio) -> abs(ratio - targetRatio) }
        ?: return 0
    if (abs(ratio - matchingFade.second) > 0.02f) return 0

    val duration = note.noteDuration.toDouble()
    if (endingPoint.positionInSixteenths < duration - 0.5) return 0
    for (point in expressionPoints) {
      val progress = (point.positionInSixteenths / duration).toFloat().coerceIn(0f, 1f)
      val expectedExpression = startingExpression + (endingExpression - startingExpression) * progress
      if (abs((point.expression ?: startingExpression) - expectedExpression) > 0.03f) return 0
    }
    return matchingFade.first
  }

  private fun getAbsoluteSemitone(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Int = note.intervalFromRo + register.registerShift

  /**
   * Scales tremolo amplitude based on note frequency (absolute semitone) and register.
   * - Dai-kan: 1.0
   * - Kan: between 1.0 and 0.75 (lower frequency -> higher tremolo)
   * - Otsu: between 0.8 and 0.5 (lower frequency -> higher tremolo)
   */
  private fun calculateTremoloAmplitude(
    note: ShakuhachiNote,
    register: ShakuhachiRegister,
  ): Float {
    if (note == ShakuhachiNote.REST || note == ShakuhachiNote.PHRASE_END) return 0f

    val absoluteSemitone = getAbsoluteSemitone(note, register).toFloat()

    return when (register) {
      ShakuhachiRegister.DAI_KAN -> {
        1.0f
      }

      ShakuhachiRegister.KAN -> {
        // Range for KAN: RO_M (-1 + 12 = 11) to HI (12 + 12 = 24)
        val minSemiKan = 11f
        val maxSemiKan = 24f
        val rangeKan = maxSemiKan - minSemiKan

        // Normalize absoluteSemitone to a 0-1 scale within the KAN range
        val normalizedSemi = (absoluteSemitone - minSemiKan) / rangeKan

        // Map normalizedSemi [0, 1] to tremolo range [1.0, 0.75]
        // Lower semitone (0 on normalized) should be 1.0, higher semitone (1 on normalized) should be 0.75
        val maxTremoloKan = 1.0f
        val minTremoloKan = 0.75f
        maxTremoloKan - (normalizedSemi.coerceIn(0f, 1f) * (maxTremoloKan - minTremoloKan))
      }

      ShakuhachiRegister.OTSU -> {
        // Range for OTSU: RO_M (-1 + 0 = -1) to HI (12 + 0 = 12)
        val minSemiOtsu = -1f
        val maxSemiOtsu = 12f
        val rangeOtsu = maxSemiOtsu - minSemiOtsu

        // Normalize absoluteSemitone to a 0-1 scale within the OTSU range
        val normalizedSemi = (absoluteSemitone - minSemiOtsu) / rangeOtsu

        // Map normalizedSemi [0, 1] to tremolo range [0.8, 0.5]
        // Lower semitone (0 on normalized) should be 0.8, higher semitone (1 on normalized) should be 0.5
        val maxTremoloOtsu = 0.8f
        val minTremoloOtsu = 0.5f
        maxTremoloOtsu - (normalizedSemi.coerceIn(0f, 1f) * (maxTremoloOtsu - minTremoloOtsu))
      }
    }
  }
}
