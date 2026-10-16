# Model Kinko U and instrument-relative meri targets

## Scope

Improve the shared pitch model for source-backed Kinko exercise pitches that are not represented by the current fixed equal-tempered note set. The June 2026 guide describes U as an Otsu pitch associated with Chi-meri and explains that Tsu-meri targets depend on embouchure, half-holing, and reduced volume; it also notes that real pitch stability and fingering vary by instrument and context.

## Acceptance criteria

- Define U as a distinct, source-documented note identity only after confirming its placement and register mapping against a reliable fingering/pitch reference; do not alias it to `CHI_M` solely because both descriptions mention related pitch.
- Support measured instrument-relative targets/calibration for relevant meri notes without silently replacing the shared equal-tempered fallback for existing songs.
- Keep note glyph, register, pitch target, and fingering alternatives distinct; do not use `HI` as a proxy for a source-specific pitch.
- Add tests for serialization, text input, playback target resolution, calibration fallback, and accepted ranges, based on cited guide examples.
- Document the guide's dynamic-performance instructions as teaching guidance, not as automatically inferred fingering or guaranteed calibration values.

## Sources

[Exercise reference](../reference/kinko-notation-exercises.md), June 2026 guide pp. 50–53; compare the app's documented pitch limits in [Kinko notation](../reference/kinko-notation.md).
