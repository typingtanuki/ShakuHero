package com.shaku.hero.data.notation

import com.shaku.hero.data.CardStyle
import com.shaku.hero.data.NotationStyle

object NotationFactory {
  fun getNotation(
    notationStyle: NotationStyle,
    cardStyle: CardStyle,
  ): ShakuhachiNotation =
    when (notationStyle) {
      NotationStyle.CHIKUHO -> ChikuhoNotation(cardStyle)
      NotationStyle.WESTERN -> WesternNotation()
      else -> KinkoNotation(cardStyle)
    }
}
