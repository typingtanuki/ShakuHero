package com.shaku.hero.ui

enum class PlayMode(
  val title: String,
  val description: String,
) {
  LISTEN("Listen", "Listen to a song without pitch matching."),
  TRAINING("Training", "Play along with Piece Learning enabled."),
  PLAY_ALONG("Play Along", "Choose a song and play along freely."),
  CHALLENGE("Challenge", "Test your pitch matching."),
  LEARN("Learn", "Open the beginner course."),
}
