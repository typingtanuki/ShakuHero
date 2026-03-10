# NoteFrequencyConverter

A utility class for converting between musical notes and frequencies in the Shakuhachi Hero project.

## Overview

The `NoteFrequencyConverter` object provides functions to convert between:
- Western note names (e.g., "C", "D#", "A4") and frequencies in Hz
- Frequencies in Hz and western note names
- MIDI note numbers and frequencies/note names

## Usage Examples

### Convert Note to Frequency

```kotlin
// Convert A4 to frequency
val a4Freq = NoteFrequencyConverter.noteToFrequency("A4")
println("$a4Freq Hz")  // Output: 440.0 Hz

// Convert C4 to frequency
val c4Freq = NoteFrequencyConverter.noteToFrequency("C4")
println("$c4Freq Hz")  // Output: 261.63 Hz
```

### Convert Frequency to Note

```kotlin
// Convert frequency back to note name
val note = NoteFrequencyConverter.frequencyToNote(440.0f)
println("$note")  // Output: A4

val note2 = NoteFrequencyConverter.frequencyToNote(261.63f)
println("$note2")  // Output: C4
```

### MIDI Conversions

```kotlin
// Convert note to MIDI number
val midiNote = NoteFrequencyConverter.noteToMidiNote("C4")
println("$midiNote")  // Output: 60

// Convert MIDI number to frequency
val freq = NoteFrequencyConverter.midiNoteToFrequency(69)
println("$freq Hz")  // Output: 440.0 Hz
```

### Sharp and Flat Notes

The converter handles both sharp (#) and flat (b) notation:

```kotlin
// These produce the same frequency
val dSharp = NoteFrequencyConverter.noteToFrequency("D#4")
val eFlat = NoteFrequencyConverter.noteToFrequency("Eb4")
println("${dSharp == eFlat}")  // Output: true
```

### Notes Without Octave Specification

When no octave is specified, the converter defaults to octave 4:

```kotlin
val cFreq = NoteFrequencyConverter.noteToFrequency("C")
println("$cFreq Hz")  // Output: 261.63 Hz (C4)
```

## Supported Note Formats

- `"C"`, `"D#"`, `"Eb"` - Notes without octave (defaults to octave 4)
- `"C4"`, `"D#3"`, `"A5"` - Notes with explicit octave
- Both sharp (`#`) and flat (`b`) notation are supported

## Available Functions

| Function                                      | Description                  | Example                                  |
|-----------------------------------------------|------------------------------|------------------------------------------|
| `noteToFrequency(noteName: String)`           | Convert note to frequency    | `noteToFrequency("A4")` → 440.0f         |
| `frequencyToNote(frequency: Float)`           | Convert frequency to note    | `frequencyToNote(440.0f)` → "A4"         |
| `midiNoteToFrequency(midiNote: Int)`          | MIDI note to frequency       | `midiNoteToFrequency(69)` → 440.0f       |
| `frequencyToMidiNote(frequency: Float)`       | Frequency to MIDI note       | `frequencyToMidiNote(440.0f)` → 69       |
| `noteToMidiNote(noteName: String)`            | Note to MIDI note            | `noteToMidiNote("C4")` → 60              |
| `midiNoteToNote(midiNote: Int)`               | MIDI note to note name       | `midiNoteToNote(69)` → "A4"              |
| `getNotesInOctave(octave: Int)`               | Get all notes in octave      | `getNotesInOctave(4)` → List of 12 notes |
| `getAllNotes(minOctave: Int, maxOctave: Int)` | Get all notes across octaves | `getAllNotes(3, 5)` → 36 notes           |

## Technical Details

- Standard tuning: A4 = 440 Hz
- Uses MIDI note numbering (C-1 = -1, C0 = 0, C1 = 12, ..., A4 = 69)
- Frequency calculation uses the formula: `f = f0 × 2^((n-n0)/12)` where:
  - `f` is the resulting frequency
  - `f0` is the reference frequency (A4 = 440 Hz)
  - `n` is the MIDI note number
  - `n0` is the reference MIDI note number (69 for A4)
