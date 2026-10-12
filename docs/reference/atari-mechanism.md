# Atari strike effect reference

ShakuHero can add a short pitch transition when its tone player re-articulates a note. This generated-tone effect is called Atari in the code and should not be confused with a complete simulation of a player's finger strike.

## Behavior

`ShakuhachiNote.atariNote()` maps supported notes to the next strike target (for example Ro → Tsu, Tsu → Re, Chi → Tsu, and Ri → Chi). Meri variants use corresponding mappings where defined; dai-meri variants fall back to a meri target. The pitch table supplies the mapped target frequency to the tone generator.

When triggered, `ToneGenerator` applies a restrained pitch excursion for about 30 ms: it eases toward 30% of the supplied frequency interval over the first 15% of that window, then eases back to the note pitch. It no longer forces sustain decay or raises the amplitude envelope, so re-articulation does not create an extra loudness jump. Without an explicit target frequency it uses a small downward excursion. This is a simplified guide-tone effect, not a physically validated model of atari.

This behavior applies to generated guide tones. It does not change microphone pitch analysis or teach/verify the physical technique. Mapping details are maintained in `data/ShakuhachiNote.kt` and the synthesis effect in `audio/ToneGenerator.kt`.
