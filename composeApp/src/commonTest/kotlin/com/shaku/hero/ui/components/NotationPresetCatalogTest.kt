package com.shaku.hero.ui.components

import com.shaku.hero.data.notation.NotationPreset
import com.shaku.hero.data.notation.NoteGlyphSet
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NotationPresetCatalogTest {
  @Test
  fun builtInPresetsAndLabelsAreShared() {
    assertEquals(
      listOf(
        NotationPreset.Kinko,
        NotationPreset.Ksk,
        NotationPreset.Chikuho,
        NotationPreset.Tozan,
        NotationPreset.Myoan,
        NotationPreset.MyoanNumbers,
        NotationPreset.Western,
      ),
      NotationPresetCatalog.builtInPresets,
    )
    assertEquals(
      listOf("Kinko", "KSK", "Chikuho", "Tozan", "Myōan", "Myōan numbers", "Western"),
      NotationPresetCatalog.builtInPresets.map(NotationPresetCatalog::label),
    )
    assertEquals("Custom", NotationPresetCatalog.label(null))
  }

  @Test
  fun matchingDistinguishesBuiltInAndCustomSettings() {
    assertEquals(
      NotationPreset.Tozan,
      NotationPresetCatalog.matchingBuiltIn(NotationPreset.Tozan.toSettings()),
    )

    val customSettings =
      NotationPreset.Kinko
        .toSettings()
        .copy(noteGlyphSet = NoteGlyphSet.KINKO_ROMAJI, presetId = null)

    assertNull(NotationPresetCatalog.matchingBuiltIn(customSettings))
  }
}
