# Add richer song tone generation

## Current state

The existing tone generator is intentionally concise and focused on playback. The standalone `ShakuhachiSoundModel` prototype provides sample-level harmonic shaping, breath envelopes, smooth note transitions, and a generic fingering-openness control. It is not connected to playback and is not a measured air-column or bamboo model.

## Scope

Develop a separate sound path for listening to converted MIDI and exploring song phrasing when a suitable recording is hard to find. Do not change the existing focused playback experience.

## Acceptance considerations

- Compare rendered samples with recordings before extending or presenting the prototype as an instrument model.
- Add a separate human-performance expression layer for plausible atari, ornaments, and flourishes. Make clear these are interpretations, not authoritative school-specific readings, and allow neutral rendering for comparison.
- Integrate separately for converted MIDI/song playback. Check responsiveness, stable timing, resource cleanup, and comparison of expressive and neutral playback.
- Treat physical accuracy and school-specific interpretation as unverified unless validated; preserve the existing generator for its current use.
