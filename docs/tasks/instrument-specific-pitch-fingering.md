# Add per-instrument pitch calibration

## Goal

Let learners measure pitch targets for their own instrument without replacing the equal-tempered fallback or school-specific guidance.

## Acceptance criteria

- Store measured targets and accepted ranges by note, instrument length, and register.
- Apply matching measured targets and preserve existing fallbacks for uncalibrated combinations.
- Persist calibration on desktop and Android.
- Test fallback, persistence, unsupported combinations, and target selection.

Alternate-fingering selection is tracked separately in bead `shaku-hero-ck7` and remains gated on qualified review.
