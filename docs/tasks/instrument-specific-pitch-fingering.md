# Expand instrument-specific pitch and fingering guidance

## Goal

Make pitch and fingering practice less dependent on one equal-tempered note/fingering approximation.

## Acceptance criteria

- Support additional user-measured pitch targets and accepted ranges beyond the currently calibrated school-specific subset, with clear per-length/register scope.
- Represent verified alternative fingerings separately from note identity, register, and pitch target.
- Keep equal-tempered targets as explicit fallbacks and preserve current behavior for uncalibrated notes.
- Record the source/teacher context for any school-specific alternative; do not imply a technique is universal.
- Add tests for calibration fallback, persistence, unsupported combinations, and alternate-fingering selection.
