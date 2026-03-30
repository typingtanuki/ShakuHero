# ShakuhachiLengthToMidiConverter

Convert shakuhachi lengths (in cm) into RO-note MIDI numbers, frequencies, and western note names.

---

## Tutorials (Learning-oriented)

### 1) Convert a length to a RO note frequency
Use `lengthToRoFrequency` to get the RO note’s frequency for a given shakuhachi length.

```kotlin
val freq = ShakuhachiLengthToMidiConverter.lengthToRoFrequency(54.5f)
println(freq) // ≈ 294 Hz (uses the closest standard length; D4, rounded to nearest whole Hz)
```

### 2) Convert a length to a RO note name
Use `lengthToRoNote` to map the same length to the western note name.

```kotlin
val note = ShakuhachiLengthToMidiConverter.lengthToRoNote(54.5f)
println(note) // e.g. D4
```

---

## How-to Guides (Task-oriented)

### Get the RO MIDI note number
```kotlin
val midi = ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(54.5f)
println(midi) // e.g. 62 (D4)
```

### Use the closest standard length
If the length is not a standard value, the converter finds the closest standard length.

```kotlin
val midi = ShakuhachiLengthToMidiConverter.lengthToRoMidiNote(55.0f)
// Uses the closest standard length (54.5f)
```

### List the supported standard lengths
```kotlin
val lengths = ShakuhachiLengthToMidiConverter.STANDARD_LENGTHS
println(lengths) // 40.0, 43.0, 46.0, ...
```

---

## Reference (API)

### `lengthToRoMidiNote(length: Float): Int`
Convert a shakuhachi length (cm) into the RO note’s MIDI number.

**Behavior**
- Uses the closest standard length in `STANDARD_LENGTHS`.

**Throws**
- `IllegalStateException` if no standard lengths are defined.
- `IllegalArgumentException` if no MIDI mapping exists for the closest length.

---

### `lengthToRoFrequency(length: Float): Float`
Convert a shakuhachi length (cm) into the RO note’s frequency in Hz (rounded to the nearest whole Hz).

---

### `lengthToRoNote(length: Float): String`
Convert a shakuhachi length (cm) into the RO note’s western note name.

---

### `STANDARD_LENGTHS: List<Float>`
Ascending list of supported standard lengths (cm).

---

## Explanation (Concepts)

### RO note mapping
The RO note is the fundamental (Otsu register) pitch for a given shakuhachi length. Each standard length maps to a specific RO MIDI note.

### Closest-length selection
When a provided length is not a standard length, the converter chooses the nearest standard value. This ensures stable results for real-world measurements.

### Frequency computation
Frequencies are derived from MIDI numbers using standard tuning (A4 = 440 Hz) through `NoteFrequencyConverter`.