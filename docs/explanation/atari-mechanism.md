# Atari (Strike) Mechanism

The Atari is a traditional Shakuhachi technique where a note is briefly re-articulated or "struck" with a higher pitch to create a sharp, rhythmic accent. In ShakuHero, this is implemented as a synthesis effect to provide a more authentic playing experience.

## Why use Atari?

In traditional Shakuhachi music, notes are often repeated or accented using a quick finger tap (strike). Simply restarting the same frequency sounds mechanical and "electronic." The Atari adds:
*   **Rhythmic Definition**: Clearly marks the start of a repeated note.
*   **Authenticity**: Mimics the physical behavior of bamboo and air columns when a hole is briefly covered and uncovered.
*   **Expression**: Provides the "pop" characteristic of the flute's articulation.

## How it works

When the software triggers a note that is the same as the previous one (or within a short time window), the `ToneGenerator` executes the following sequence over approximately 30ms:

1.  **Pitch Shift**: The frequency immediately jumps to the `atariFrequency` (defined by the [Pitch Mappings](#pitch-mappings)).
2.  **Amplitude Spike**: The volume envelope is boosted to ensure the strike is audible, even if the previous note was decaying.
3.  **Frequency Glide**: The pitch smoothly interpolates from the strike pitch back to the target pitch.
4.  **Phase Reset**: Internal oscillator phases are maintained to avoid harsh clicking, while the sustain factor is reset to 1.0 for a fresh articulation.

## Pitch Mappings

Atari targets are not arbitrary; they follow the physical fingering logic of the instrument where the player usually "strikes" with the finger immediately above the current note's highest closed hole.

| Base Note   | Atari Target | Fingering Logic                 |
|:------------|:-------------|:--------------------------------|
| **RO** (ロ)  | **TSU** (ツ)  | Hole 5 strike                   |
| **TSU** (ツ) | **RE** (レ)   | Hole 4 strike                   |
| **CHI** (チ) | **TSU** (ツ)  | Hole 5 strike (Cross-fingering) |
| **RI** (リ)  | **CHI** (チ)  | Hole 3 strike                   |
| **HI** (ヒ)  | **RI** (リ)   | Hole 2 strike                   |

### Special Rules for Meri & Dai-Meri

To maintain the harmonic relationship of lowered pitches:
*   **Meri** notes strike their Meri equivalent (e.g., `TSU_M` strikes `RE_M`).
*   **Dai-Meri** notes (which are even lower) strike the **Meri** equivalent of the target (e.g., `RI_DM` strikes `CHI_M`).

## Technical Implementation Details

For developers looking at the source code:
*   **`ToneGenerator.kt`**: Contains the core DSP logic for the frequency interpolation and envelope boosting.
*   **`TonePlayerAndroid.kt`**: Uses a 64-sample chunk size and `PERFORMANCE_MODE_LOW_LATENCY` to ensure the 30ms effect isn't delayed by system audio buffers.
*   **`ShakuhachiNote.kt`**: Defines the `atariNote()` mapping function.
