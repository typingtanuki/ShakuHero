# Import printed scores and align recordings

## Goal

Reduce manual setup when a learner wants to practise from a printed score or an existing performance recording.

## Implemented scope

- Offline Tesseract OCR on Android and desktop, packaged with the Japanese vertical model, supports upright printed vertical Kinko-kana input. It produces editable notation with per-event confidence and preserves the source image.
- Users can correct note, register, and rhythm in the notation editor. WAV/MP3 pitch-based alignment can be reviewed and manually corrected before measured durations are applied.
- Western staff notation, other schools, and edition-specific coverage are not supported or claimed. OCR does not infer score timing; alignment and confidence are estimates.

## Remaining validation

- Regression tests cover parsing, confidence propagation, import/image retention, alignment, and storage behavior. Permission-cleared real score samples and external review are not yet available; the feature has not been validated against real printed editions.
- Do not claim edition coverage until permission-cleared sample validation is complete.
