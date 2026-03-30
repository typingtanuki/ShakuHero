# NoteFrequencyConverter

Utilities for converting between western note names, MIDI notes, and frequencies used in Shakuhachi Hero.

---

## Tutorials (Learning-oriented)

### 1) Your first conversion: note → frequency
Use `noteToFrequency` to convert a western note (e.g., `A4`, `C#3`) into Hz.

```kotlin
val a4 = NoteFrequencyConverter.noteToFrequency("A4")
println(a4) // 440.0

val c4 = NoteFrequencyConverter.noteToFrequency("C4")
println(c4) // 261.63
```

### 2) Frequency → note name
Use `frequencyToNote` to map Hz back to the nearest note name (rounded to the closest MIDI note using A4 = 440 Hz).

```kotlin
val note = NoteFrequencyConverter.frequencyToNote(440.0f)
println(note) // A4
```

---

## How-to Guides (Task-oriented)

### Convert between MIDI and frequency
```kotlin
val midi = NoteFrequencyConverter.noteToMidiNote("C4") // 60
val freq = NoteFrequencyConverter.midiNoteToFrequency(69) // 440.0
val note = NoteFrequencyConverter.midiNoteToNote(69) // A4
```

### Handle sharps and flats
Flats are normalized to equivalent sharps internally.

```kotlin
val dSharp = NoteFrequencyConverter.noteToFrequency("D#4")
val eFlat = NoteFrequencyConverter.noteToFrequency("Eb4")
println(dSharp == eFlat) // true
```

### Use a default octave
If no octave is provided, octave 4 is assumed.

```kotlin
val c = NoteFrequencyConverter.noteToFrequency("C")
println(c) // 261.63 (C4)
```

---

## Reference (API)

### `noteToFrequency(noteName: String): Float`
Convert a western note name to frequency in Hz (rounded to the nearest whole Hz).

**Supported formats**
- `C`, `D#`, `Eb` (no octave, defaults to octave 4)
- `C4`, `D#3`, `A5` (with octave)

**Parsing behavior**
- Note letters are case-insensitive (`c#4` is treated as `C#4`).
- Flats are normalized to their sharp equivalents (e.g., `Eb` → `D#`).

**Throws**
- `IllegalArgumentException` for invalid note names.

---

### `frequencyToNote(frequency: Float): String`
Convert a frequency to the nearest western note name (e.g., `A4`, `C#3`). The frequency is rounded to the closest MIDI note using A4 = 440 Hz as the reference.

---

### `frequencyToMidiNote(frequency: Float): Int`
Convert frequency in Hz to a MIDI note number.

---

### `midiNoteToFrequency(midiNote: Int): Float`
Convert a MIDI note number to frequency in Hz (rounded to the nearest whole Hz).

**Valid range**
- `0..127`

---

### `noteToMidiNote(noteName: String): Int`
Convert a western note name to a MIDI note number.

---

### `midiNoteToNote(midiNote: Int): String`
Convert a MIDI note number to a western note name.

**Valid range**
- `0..127`

---

### `getWesternNoteNameFromMidi(midiNote: Int): String`
Convert a MIDI note number to a western note name without range checking. Use this when you already have a valid MIDI note.

---

### `getNotesInOctave(octave: Int): List<NoteFrequency>`
Return all standard notes with frequencies for a given octave.

---

### `getAllNotes(minOctave: Int, maxOctave: Int): List<NoteFrequency>`
Return all standard notes with frequencies across multiple octaves.

---

## Explanation (Concepts)

### Standard tuning
All calculations use **A4 = 440 Hz** as the reference.

### MIDI note numbering
MIDI numbers follow the standard mapping:

- `C-1 = 0`
- `C0 = 12`
- `C1 = 24`
- `C4 = 60`
- `A4 = 69`

### Frequency formula
Frequency is computed from MIDI number using:

```kotlin
f = f0 × 2^((n - n0) / 12)
```

Where:
- `f` is the resulting frequency
- `f0` is the reference frequency (A4 = 440 Hz)
- `n` is the MIDI note number
- `n0` is the reference MIDI note number (69 for A4)