package com.shaku.hero.ui.components

internal data class SongIndexTarget(
  val title: String,
  val itemIndex: Int,
)

internal data class SongCharacterIndexEntry(
  val character: String,
  val itemIndex: Int,
)

internal fun buildSongCharacterIndex(targets: List<SongIndexTarget>): List<SongCharacterIndexEntry> {
  val firstTargetByCharacter = linkedMapOf<String, SongCharacterIndexEntry>()
  targets.forEach { target ->
    val title = target.title.trimStart()
    if (title.isEmpty()) return@forEach
    val character = title.first().uppercase()
    val existingTarget = firstTargetByCharacter[character]
    if (existingTarget == null || target.itemIndex < existingTarget.itemIndex) {
      firstTargetByCharacter[character] = SongCharacterIndexEntry(character, target.itemIndex)
    }
  }
  return firstTargetByCharacter.values.sortedBy { entry -> entry.itemIndex }
}
