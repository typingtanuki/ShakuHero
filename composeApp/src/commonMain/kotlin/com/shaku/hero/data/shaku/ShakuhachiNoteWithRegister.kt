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
    val noteDuration: Int, // Duration of this note, in 16th notes (min 1, 0 for rest)
    val pauseDuration: Int, // Pause after this note, in 16th notes (can be 0)
)
