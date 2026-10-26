package com.shaku.hero.data

object GuidedExerciseCatalog {
  val exercises =
    listOf(
      exercise(
        id = "guided-long-tones",
        title = "Long tones",
        notation = "ロ---- リ---- ツ---- レ---- チ----",
        practiceTip = "Hold each note steadily. Aim for an even tone and centered pitch.",
      ),
      exercise(
        id = "guided-scale",
        title = "Slow scale",
        notation = "ロリツレチレツリロ",
        practiceTip = "Play the scale slowly in both directions. Keep each transition smooth.",
      ),
      exercise(
        id = "guided-breaths",
        title = "Phrasing and breath",
        notation = "ロ||0||リ||0||ツ||0||レ||",
        practiceTip = "Use the rests as quiet breaths; keep the pulse steady between phrases.",
      ),
      exercise(
        id = "guided-meri-pitch-finder",
        title = "Meri pitch finder",
        notation = "ロ---- ロメ---- ツ---- ツメ---- レ---- レメ---- チ---- チメ---- リ---- リメ---- ヒ---- ヒメ----",
        practiceTip =
          "Match the reference note, then lower the pitch for the meri note. Use the live pitch feedback and fingering chart to find a steady tone.",
      ),
      exercise(
        id = "guided-first-melody",
        title = "First melody",
        notation = "ロリツレチツレリロ",
        practiceTip = "Play the short melody slowly, keeping an even pulse through each note change.",
      ),
      exercise(
        id = "guided-dai-meri-pitch-finder",
        title = "Dai-meri pitch finder",
        notation = "ツ---- ツ大メ---- リ---- リ大メ----",
        practiceTip =
          "Match the reference note, then lower it further for dai-meri. Keep the tone steady and use the live pitch feedback and fingering chart to adjust.",
      ),
    )

  private fun exercise(
    id: String,
    title: String,
    notation: String,
    practiceTip: String,
  ): ShakuhachiSong =
    ShakuhachiSong(
      id = id,
      title = title,
      notes = SongNotationParser.parseNotation(notation).second,
      practiceTip = practiceTip,
    )
}
