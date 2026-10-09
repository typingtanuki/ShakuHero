# Atari strike effect reference

ShakuHero can add a short pitch transition when its tone player re-articulates a note. This generated-tone effect is called Atari in the code and should not be confused with a complete simulation of a player's finger strike.

## Behavior

`ShakuhachiNote.atariNote()` maps supported notes to the next strike target (for example Ro → Tsu, Tsu → Re, Chi → Tsu, and Ri → Chi). Meri variants use corresponding mappings where defined; dai-meri variants fall back to a meri target. The pitch table supplies the mapped target frequency to the tone generator.

When triggered, `ToneGenerator` starts a roughly 30 ms transition toward the supplied frequency factor, restores the sustain decay, and raises a quiet envelope to an audible minimum. It then returns the frequency factor toward the note's target. The implementation also has a default factor if no explicit target is provided.

This behavior applies to generated guide tones. It does not change microphone pitch analysis or teach/verify the physical technique. Mapping details are maintained in `data/ShakuhachiNote.kt` and the synthesis effect in `audio/ToneGenerator.kt`.
