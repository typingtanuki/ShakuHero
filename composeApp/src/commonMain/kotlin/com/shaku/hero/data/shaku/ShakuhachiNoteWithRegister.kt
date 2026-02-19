package com.shaku.hero.data.shaku

import com.shaku.hero.data.ShakuhachiNote
import com.shaku.hero.data.ShakuhachiRegister

/**
 * Data class representing a Shakuhachi note with its register.
 * This is the canonical representation for a shakuhachi note in the app.
 */
data class ShakuhachiNoteWithRegister(
    val note: ShakuhachiNote,
    val register: ShakuhachiRegister,
    val pauseDuration: Long = 0L, // Pause after this note, in milliseconds
)
