package com.shaku.hero.data.notation

import kotlin.test.Test
import kotlin.test.assertEquals

class NotationAppearanceTest {
  @Test
  fun builtInPresetRetainsSharedAppearance() {
    val preset = NotationPreset.Tozan.toSettings()
    val activeAppearance =
      NotationPreset.Kinko
        .toSettings()
        .copy(notationFont = NotationFont.CLASSICAL, notationFontScale = 1.25f)

    assertEquals(
      preset.copy(notationFont = NotationFont.CLASSICAL, notationFontScale = 1.25f),
      preset.withSharedAppearanceFrom(activeAppearance),
    )
  }

  @Test
  fun customPresetRetainsSharedAppearance() {
    val custom = NotationPreset.Custom(NotationPreset.Kinko.toSettings()).toSettings()
    val activeAppearance =
      NotationPreset.Tozan
        .toSettings()
        .copy(notationFont = NotationFont.CLASSICAL, notationFontScale = 1.25f)

    assertEquals(
      custom.copy(notationFont = NotationFont.CLASSICAL, notationFontScale = 1.25f),
      custom.withSharedAppearanceFrom(activeAppearance),
    )
  }
}
