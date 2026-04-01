# Atari (Strike) Mechanism

The Atari is a traditional Shakuhachi technique where a note is briefly re-articulated or "struck" with a higher pitch to create a sharp, rhythmic accent.

## Mechanism

When a note is repeated or re-articulated quickly, the `ToneGenerator` triggers an Atari effect:

1.  **Pitch Dip**: The frequency briefly jumps to the `atariFrequency` before returning to the target frequency.
2.  **Articulation**: The volume envelope is boosted (clamped to a minimum of 0.5) and the sustain decay is reset to 1.0.
3.  **Duration**: The effect lasts for approximately 30ms (interpolated).

## Pitch Mappings

Atari frequencies are calculated based on the following musical rules:

| Base Note   | Atari Target |
|:------------|:-------------|
| **RO** (ロ)  | **TSU** (ツ)  |
| **TSU** (ツ) | **RE** (レ)   |
| **CHI** (チ) | **TSU** (ツ)  |
| **RI** (リ)  | **CHI** (チ)  |
| **HI** (ヒ)  | **RI** (リ)   |

### Meri & Dai-Meri Rules

*   **Meri** notes strike their Meri equivalent (e.g., `TSU_M` → `RE_M`).
*   **Dai-Meri** notes strike the **Meri** equivalent of the target (e.g., `RI_DM` → `CHI_M`).

## Technical Implementation

*   **Android Latency**: Optimized using `PERFORMANCE_MODE_LOW_LATENCY` and a 64-sample buffer chunk to ensure the Atari feels responsive.
*   **Consistency**: Each note trigger is assigned a unique `currentNoteId` to prevent race conditions from overlapping `stopTone` calls.
