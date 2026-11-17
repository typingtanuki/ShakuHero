package com.shaku.hero.data.notation

import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys

@Serializable
enum class NoteGlyphSet {
  KINKO_KANA,
  KSK_KANA,
  FUHOU_KANA,
  TOZAN_KANA,
  MYOAN_KANA,
  MYOAN_NUMBERS,
  KINKO_ROMAJI,
  FUHOU_ROMAJI,
  NUMBERS,
  WESTERN,
}

fun NoteGlyphSet.supportsU(): Boolean = this == NoteGlyphSet.KSK_KANA || this == NoteGlyphSet.TOZAN_KANA

fun NoteGlyphSet.isMyoan(): Boolean = this == NoteGlyphSet.MYOAN_KANA || this == NoteGlyphSet.MYOAN_NUMBERS

@Serializable
enum class NoteLayout {
  CARD,
  DYNAMIC,
  WESTERN,
}

@Serializable
enum class RegisterGlyphSet {
  KANJI,
  ROMAJI,
  NUMBERS,
  TOZAN_DOTS,
  CHIKUHO_DOTS,
  MYOAN_DOTS,
}

@Serializable
enum class CardSize {
  PROPORTIONAL,
  SEMI_PROPORTIONAL,
  FIXED,
}

@Serializable
enum class TimingNotation {
  KINKO_DOTS,
  CHIKUHO_TICKS,
  TOZAN_TICKS,
  MYOAN_SPATIAL,
  NONE,
}

@Serializable
enum class NotationPresetId {
  KINKO,
  KSK,
  TOZAN,
}

@Serializable
enum class NotationFont {
  READABLE,
  CLASSICAL,
}

@OptIn(ExperimentalSerializationApi::class)
@Serializable
@JsonIgnoreUnknownKeys
data class NotationSettings(
  val noteGlyphSet: NoteGlyphSet,
  val registerGlyphSet: RegisterGlyphSet,
  val cardSize: CardSize,
  val timingNotation: TimingNotation,
  val layout: NoteLayout,
  val presetId: NotationPresetId? = null,
  val notationFont: NotationFont = NotationFont.READABLE,
  val notationFontScale: Float = 1f,
)

fun NotationSettings.withSharedAppearanceFrom(activeSettings: NotationSettings): NotationSettings =
  copy(
    notationFont = activeSettings.notationFont,
    notationFontScale = activeSettings.notationFontScale,
  )

fun NotationSettings.withKskGlyphSetMigration(): NotationSettings =
  if (presetId == NotationPresetId.KSK && noteGlyphSet == NoteGlyphSet.KINKO_KANA) {
    copy(noteGlyphSet = NoteGlyphSet.KSK_KANA)
  } else {
    this
  }

private fun myoanSettings(glyphSet: NoteGlyphSet): NotationSettings =
  NotationSettings(
    noteGlyphSet = glyphSet,
    registerGlyphSet = RegisterGlyphSet.MYOAN_DOTS,
    cardSize = CardSize.PROPORTIONAL,
    timingNotation = TimingNotation.MYOAN_SPATIAL,
    layout = NoteLayout.CARD,
  )

@Serializable
sealed class NotationPreset {
  @Serializable
  data object Kinko : NotationPreset()

  @Serializable
  data object Ksk : NotationPreset()

  @Serializable
  data object Chikuho : NotationPreset()

  @Serializable
  data object Tozan : NotationPreset()

  @Serializable
  data object Myoan : NotationPreset()

  @Serializable
  data object MyoanNumbers : NotationPreset()

  @Serializable
  data object Dynamic : NotationPreset()

  @Serializable
  data object Western : NotationPreset()

  @Serializable
  data class Custom(
    val settings: NotationSettings,
  ) : NotationPreset()

  fun isSame(other: NotationSettings): Boolean {
    val current = toSettings()
    val timingMatches =
      other.timingNotation == current.timingNotation ||
        (this == Ksk && other.timingNotation == TimingNotation.TOZAN_TICKS)
    return (other.presetId == null || current.presetId == null || other.presetId == current.presetId) &&
      other.noteGlyphSet == current.noteGlyphSet &&
      other.registerGlyphSet == current.registerGlyphSet &&
      other.cardSize == current.cardSize &&
      timingMatches &&
      other.layout == current.layout
  }

  fun toSettings(): NotationSettings =
    when (this) {
      is Kinko ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.KINKO_KANA,
          registerGlyphSet = RegisterGlyphSet.KANJI,
          cardSize = CardSize.SEMI_PROPORTIONAL,
          timingNotation = TimingNotation.KINKO_DOTS,
          layout = NoteLayout.CARD,
          presetId = NotationPresetId.KINKO,
        )

      is Ksk ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.KSK_KANA,
          registerGlyphSet = RegisterGlyphSet.KANJI,
          cardSize = CardSize.SEMI_PROPORTIONAL,
          timingNotation = TimingNotation.KINKO_DOTS,
          layout = NoteLayout.CARD,
          presetId = NotationPresetId.KSK,
        )

      is Chikuho ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.FUHOU_KANA,
          registerGlyphSet = RegisterGlyphSet.CHIKUHO_DOTS,
          cardSize = CardSize.FIXED,
          timingNotation = TimingNotation.CHIKUHO_TICKS,
          layout = NoteLayout.CARD,
        )

      is Tozan ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.TOZAN_KANA,
          registerGlyphSet = RegisterGlyphSet.TOZAN_DOTS,
          cardSize = CardSize.SEMI_PROPORTIONAL,
          timingNotation = TimingNotation.TOZAN_TICKS,
          layout = NoteLayout.CARD,
          presetId = NotationPresetId.TOZAN,
        )

      is Myoan -> myoanSettings(NoteGlyphSet.MYOAN_KANA)

      is MyoanNumbers -> myoanSettings(NoteGlyphSet.MYOAN_NUMBERS)

      is Dynamic ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.KINKO_KANA,
          registerGlyphSet = RegisterGlyphSet.KANJI,
          cardSize = CardSize.PROPORTIONAL,
          timingNotation = TimingNotation.NONE,
          layout = NoteLayout.DYNAMIC,
        )

      is Western ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.KINKO_ROMAJI,
          registerGlyphSet = RegisterGlyphSet.ROMAJI,
          cardSize = CardSize.FIXED,
          timingNotation = TimingNotation.NONE,
          layout = NoteLayout.WESTERN,
        )

      is Custom -> settings
    }
}
