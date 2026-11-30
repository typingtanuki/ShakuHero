---

id: "notation-audio-generation"
title: "Notation-to-audio generators"
revision: 17
trailingNewlines: 0
description: "Document tone output readiness and failure behavior alongside generated playback."
quadrant: reference
---

# Notation-to-audio generators

This reference describes the audio generated from ShakuHero note events. The default guide sound is an oscillator/filter synthesizer. An optional harmonic-synthesis model is available only from the desktop notation-playback CLI. Neither path is a measured physical model of a bamboo shakuhachi.

## Playback routes and scope

The shared `TonePlayer` interface receives a target frequency, event duration, volume, expression controls, and a repeated-note articulation flag. Android practice and the normal desktop player use the shared `ToneGenerator`. The desktop `playNotation` CLI can select the alternative sound model with `--realistic` or Gradle property `-Prealistic=true`. “Realistic” is a CLI option name, not evidence that the result has been validated against a real instrument; this model is not the Android practice player.

The base note frequency comes from internal pitch identity, register, and selected shakuhachi length. Optional instrument, KSK, or Tozan pitch calibrations can override that base for configured targets; Tozan kari requires a calibration. The selected frequency is then supplied to the audio generator. Playback uses note duration plus the song tempo map; a measured audio duration, when present, takes precedence unless tempo-map scaling is required. See [notation conversion](notation-conversion.md), the [pitch guide](pitch-guide.md), and [song timing](time-signatures.md).

## Audio-output readiness

Android and desktop guide players confirm that the output endpoint is initialized before tone playback. If it cannot be opened, practice shows an actionable error and generated-tone annotation playback does not start. After connecting or selecting an output, retrying playback attempts initialization again; an app restart is not required. When source audio is available, annotation review can continue in audio-only mode. The desktop `playNotation` command reports the output failure and exits with status 1.

## Default guide-tone generator

The default generator advances one sine-wave oscillator per output sample, then shapes it through a stateful four-stage low-pass filter. It is a compact synthesized tone, not a sampled flute recording and not a sum of calibrated bamboo harmonics. Filter cutoff depends on current pitch, volume, expression, brightness, and a small vibrato-related term.

The note envelope ramps up while a note is active and ramps down after stop. Nominal attack and release durations are approximately `40 ms / attackStrength` and `75 ms / releaseStrength`; very short notes divide their actual duration into a 30% attack and 70% release. A sustain-decay control gradually reduces the level during a held note. Portamento, when enabled, smooths frequency changes rather than jumping immediately to the target. Linear volume-ramp progress freezes when playback stops and continues through release, so a fade stays quiet and a crescendo releases from its attained level.

Note-level gain changes (volume, expression and sustain-decay resets) are smoothed with a 5 ms time constant while the envelope is audible. This prevents an adjacent note from abruptly restoring gain before the preceding sound reaches silence. A cold attack seeds its requested gain directly and still uses the normal attack envelope. Vibrato and tremolo phases continue across adjacent notes and reset only at true silence; the explicit repeat-articulation dip remains separate from gain smoothing.

| Control | Current generated effect |
|---|---|
| `volume` / `endVolume` | Starts at the requested amplitude and can ramp linearly to the end amplitude over the note duration. The notation `v`/`^` syntax is converted to this start/end ramp. |
| `expression` | Scales the sample amplitude and contributes to filter cutoff. MIDI expression, channel volume, and breath-controller values can feed expression curves. |
| `attackStrength` / `releaseStrength` | Set the envelope rates; higher values shorten the respective ramp. |
| `vibrato` | Modulates pitch with a 5.5 Hz oscillator. The input is normalized from 0 to 1 and is capped at ±20 cents from the target pitch. |
| `tremoloAmplitude` | Modulates amplitude at 4 Hz. Any positive value activates tremolo; its internal mapping is nonlinear, with the deepest cycle reaching 0.5 of the unmodulated signal at maximum input. |
| `pitchBend` | Multiplies target frequency by `2^(semitones/12)`. |
| `decay` | Increases the rate of gradual sustain-level reduction. |
| `brightness` / `aftertouch` | Adjust low-pass cutoff and filter resonance, respectively. |
| `portamento` | Smooths transitions toward the target frequency. |

Expression curves are scheduled as time-ordered note/control events on the PCM sample clock. The default Android and desktop players apply note starts, control changes, and stops at their scheduled sample frames; practice and Challenge progress, plus tone-only annotation playback, follow that clock through notes, rests, seeks, speed changes, loop transitions, and pause/resume. When source audio is playing, its position remains the annotation transport and generated tone events are scheduled from that position. The interpretive song style may add a late vibrato and small pitch-bend contour to notes at least eight sixteenth units long when the score has no corresponding controls; it can also apply a modest long-note taper when no explicit volume ramp exists. Neutral style does not add those interpretive gestures.

## Repeated notes and Atari

The model flag is named `repeatArticulation`. Practice playback sets it for a playable note when the preceding event has the same internal note identity and register; an explicit repeat flag also sets it. Text notation import and export have no standalone Atari marker: `々` is rejected, and repeated notes must be written as repeated note tokens. Playback derives re-articulation from adjacent notes with the same internal note identity and register. Only an explicit `repeatArticulation` flag triggers the Atari effects; same-frequency control updates, including intermediate expression segments, do not retrigger them. The app UI's repeat mark is a display cue, separate from the text grammar.

On the default generator, repeat articulation combines two short effects:

- An approximately 8 ms amplitude shape: fade down during the first quarter, a brief zero-gain interval from 25% to 37.5% of the shape, then fade back in.
- A short pitch excursion lasting approximately 15 ms. With no explicit excursion frequency, the target is about 0.9% below the note frequency (roughly 16 cents); an explicit excursion is also damped to 15% of its requested deviation.

This is the app's synthesized rearticulation cue. It is not an acoustic simulation of a player's finger tap, and it is not triggered for every different-pitch transition. If consecutive equal-pitch notes have already been merged upstream, there is no repeated-note boundary on which to trigger it.

## Volume, tremolo, and breath from notation

Text volume prefixes `1` through `9` set the starting level to 10–90%; no prefix means full level. A note can append one through four `v` markers for a linear fade, or one through four `^` markers for a linear crescendo. Each marker changes the endpoint by 25 percentage points, and these text ramps require at least four sixteenth units. A split or requantized short segment can retain its explicit final amplitude in the song model, but text notation has no marker form for an endpoint on notes shorter than four units. These changes affect amplitude, not pitch. MIDI velocity and supported expression events also feed note volume/curves; arbitrary source curves cannot all be represented by the compact text markers.

The notation tremolo suffix `~` adds four sixteenth units of duration and enables a nonzero tremolo value calculated once from note and register. Its default amplitude is higher for lower notes: Otsu ranges from 0.8 to 0.5 across the modelled note range, Kan from 1.0 to 0.75, and Dai-kan is 1.0. Additional `~` suffixes add further duration but do not linearly increase the tremolo depth. The generator then applies its 4 Hz amplitude modulation.

A measured REST stops the current tone and waits for the rest duration. A phrase-end marker by itself does not encode an inhalation. A breath-pause event is a zero-duration marker; in song playback, it can shorten the preceding playable note by one sixteenth unit. Hero/Challenge machine playback can also add an eight-unit breath gap after a long phrase (over 48 units) when there is no sourced Kinko score-timing grid. Those scheduling rules are separate from the oscillator; the default generator does not simulate lungs, breath noise, or mura-iki noise.

## Optional desktop harmonic sound model

The alternative `ShakuhachiSoundModel` produces a fundamental plus the second through eighth sine harmonics. Upper partials fade smoothly from 90% of Nyquist to zero at Nyquist and are absent above it, preventing folded aliases. The fundamental limit remains below this fade at 22.05 and 44.1 kHz. High-register regression sweeps require folded partials below 0.001 relative amplitude and eighth-partial changes below 0.005 per 1%-Nyquist step. `fingeringOpenness` changes the level of each overtone. Frequency transitions are smoothed over roughly 15 ms; breath pressure drives an envelope with roughly 30 ms attack and 80 ms release. The desktop player maps volume/expression to starting and ending pressure, and brightness to fingering openness.

This player applies target pitch and pitch bend, volume/expression pressure, end-volume ramps, and the brightness/openness input. The model applies the default generator repeated-note amplitude dip (about 8 ms), but not its brief pitch excursion. It still does not apply vibrato, tremolo, decay, aftertouch, portamento, or attack/release strengths. It does not add mura-iki or breath-noise samples. The harmonic coefficients are hand-tuned; the checked spectral comparison against two 1.8-shaku notes did not match their measured harmonic balance. Treat it as an experimental timbre option, not a validated shakuhachi acoustic model.

## Practical review checklist

When evaluating a rendered result, check separately: target pitch and register; event start/end timing; amplitude ramp and expression points; same-note rearticulation; any extra interpretive gesture; and timbre. A correct notation parse does not prove the generator models a player's fingering, breath, Atari, or school-specific articulation accurately.

For same-time control and resume behavior, see [Expression-curve timing and resume](notation-audio-generation/expression-curve-timing-and-resume.md).
