# ShakuhachiPitchDatabase

Lookup and compute shakuhachi pitches (frequencies, western note names, fingerings, and atari notes) for a given instrument length and register.

---

## Tutorials (Learning-oriented)

### 1) Get pitches for a specific length and register
Use `getPitches` to list all pitches in a register for a given shakuhachi length.

```kotlin
val length = ShakuhachiLength.SHAKU_1_8
val register = ShakuhachiRegister.OTSU
val pitches = ShakuhachiPitchDatabase.getPitches(length, register)

println(pitches.first().note)
println(pitches.first().frequency)
```

### 2) Get pitches across all registers
Pass `null` for the register to aggregate pitches across all registers.

```kotlin
val allPitches = ShakuhachiPitchDatabase.getPitches(length, null)
println(allPitches.size)
```

---

## How-to Guides (Task-oriented)

### Find the closest pitch to a detected frequency
Use `findClosestPitch` when you have a detected frequency and want the nearest shakuhachi pitch.

```kotlin
val result = ShakuhachiPitchDatabase.findClosestPitch(
  frequency = 442.0f,
  length = length,
  register = ShakuhachiRegister.OTSU,
)

if (result != null) {
  println(result.pitch.note)
  println(result.proximity)
}
```

### Get surrounding pitches for tuning feedback
Use `findSurroundingPitches` to return upper, current, and lower pitches around a detected frequency.

```kotlin
val surrounding = ShakuhachiPitchDatabase.findSurroundingPitches(
  frequency = 442.0f,
  length = length,
  register = ShakuhachiRegister.OTSU,
)

println(surrounding?.upper)
println(surrounding?.current)
println(surrounding?.lower)
```

### Enumerate supported lengths and registers
```kotlin
val lengths = ShakuhachiPitchDatabase.getAllLengths()
val registers = ShakuhachiPitchDatabase.getAllRegisters()
```

---

## Reference (API)

### `getPitches(length: ShakuhachiLength, register: ShakuhachiRegister?): List<ShakuhachiPitch>`
Return all pitches for the given length and register.

**Behavior**
- When `register` is `null`, pitches from all registers are merged.
- When duplicates share the same frequency, RO is preferred over HI.

---

### `findClosestPitch(frequency: Float, length: ShakuhachiLength, register: ShakuhachiRegister?): PitchDetectionResult?`
Return the closest pitch and a proximity score.

**Behavior**
- Prefers main notes (`RO`, `TSU`, `RE`, `CHI`, `RI`, `HI`) when multiple pitches are equally close.

---

### `findSurroundingPitches(frequency: Float, length: ShakuhachiLength, register: ShakuhachiRegister): SurroundingPitches?`
Return the closest upper, current, and lower pitches for a detected frequency.

---

### `getAllLengths(): List<ShakuhachiLength>`
Return all supported shakuhachi lengths.

---

### `getAllRegisters(): List<ShakuhachiRegister>`
Return all supported registers.

---

## Explanation (Concepts)

### Pitches and registers
Pitches are computed from the RO MIDI note for the given length plus each note’s interval and register shift. Meri variants are one semitone below their base notes and dai-meri variants are two semitones below. This model is shared by all notation presets; instrument-specific Tozan calibration can override modified-note targets during practice.

### Atari notes
Each pitch includes an `atariFrequency`, which defaults to one semitone above the main pitch when not specified.

### Deduplication across registers
When `register` is `null`, pitches across all registers are merged by frequency. If two pitches share the same frequency, RO is preferred over HI to keep the mapping stable.

### Western note names
Western note names are derived from MIDI notes using standard tuning (A4 = 440 Hz).