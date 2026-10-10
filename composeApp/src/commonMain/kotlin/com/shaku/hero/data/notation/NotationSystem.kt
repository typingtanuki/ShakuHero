package com.shaku.hero.data.notation

import kotlinx.serialization.Serializable

@Serializable
enum class NoteGlyphSet {
  KINKO_KANA,
  FUHOU_KANA,
  TOZAN_KANA,
  MYOAN_KANA,
  KINKO_ROMAJI,
  FUHOU_ROMAJI,
  NUMBERS,
  WESTERN,
}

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
data class NotationSettings(
  val noteGlyphSet: NoteGlyphSet,
  val registerGlyphSet: RegisterGlyphSet,
  val cardSize: CardSize,
  val timingNotation: TimingNotation,
  val layout: NoteLayout,
)

@Serializable
sealed class NotationPreset {
  @Serializable
  data object Kinko : NotationPreset()

  @Serializable
  data object Chikuho : NotationPreset()

  @Serializable
  data object Tozan : NotationPreset()

  @Serializable
  data object Myoan : NotationPreset()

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
    return other.noteGlyphSet == current.noteGlyphSet &&
      other.registerGlyphSet == current.registerGlyphSet &&
      other.cardSize == current.cardSize &&
      other.timingNotation == current.timingNotation &&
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
        )

      is Myoan ->
        NotationSettings(
          noteGlyphSet = NoteGlyphSet.MYOAN_KANA,
          registerGlyphSet = RegisterGlyphSet.MYOAN_DOTS,
          cardSize = CardSize.PROPORTIONAL,
          timingNotation = TimingNotation.MYOAN_SPATIAL,
          layout = NoteLayout.CARD,
        )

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
