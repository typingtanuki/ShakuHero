# Release notes

## Unreleased

- Document the private local evaluation corpus's reuse limits and coverage gaps.
- Correct source-time mapping and sample-rate-scaled frame geometry in pYIN event diagnostics; label raw detector evidence and provisional score alignment explicitly.
- Improve primary and secondary action-card text/icon contrast across light and dark themes to at least 4.5:1.
- Add keyboard- and screen-reader-accessible annotation timeline selection and edit, split, and merge actions.
- Replace marker-only GOT annotation with a landscape spectrogram editor, pYIN note timeline editing, source playback controls, scrubbing, and synchronized generated-tone comparison. Edits are session-local and leave bundled notation unchanged.
- Give the annotation spectrogram a black background, bright red/blue track colors, and bright green overlap.
- Merge short meri-only pitch shifts into the following longer tone and filter short register excursions bracketed by notes in the same register.
- Reduce bounded-vibrato pitch fragmentation and choose flute length from decoded or supported pYIN candidates.
- Scale transcription windows and hops with source sample rate, honor pYIN analysis timestamps, and consume final partial grouping frames.
- Report pYIN candidate score and supported-pitch coverage separately, surface ambiguous length inference, and remove the uncalibrated 80% transcription-score exit gate.
- Retain raw pYIN F0 contours alongside quantized transcription labels and overlay periodicity support in GOT annotation for manual gesture review.
- Keep per-event acoustic F0 separate from ambiguous pitch-table identities, mark ambiguous annotation events, and expose candidates for manual review without inferring fingering.
- Share pitch-fit, fingering/meri, register and transition scoring between MIDI import and audio transcription; retain ambiguous candidates for manual review.
- Add test-only event-level transcription metrics for GOT event-count, relative-pitch, duration, and onset diagnostics.
- Validate the REIROH 1.8 basic-scale crop against its full six-event pitch sequence and provisional per-event timing targets.
- Preserve detected rests and short pitch events by default, expose aggressive cleanup explicitly, and flag low-support pitch events for review in the notation editor.
- Reject prior-only pYIN noise candidates while retaining acoustically weak pitches supported by a stable four-frame candidate run.
- Add test-only event-level pYIN candidate uncertainty and RMS diagnostics for the labeled 1.8 scale and provisional GOT alignments.
- Add a test-only pYIN harmonic-candidate diagnostic for provisional GOT passage alignments; no scoring changes without held-out evidence.
- Add test-only raw-audio pYIN candidate-mass alignment for GOT passage selection with per-tune pitch shift and event-level boundary diagnostics; no production boundary adjustment was supported.
- Add test-only local pYIN transition-likelihood boundary estimates for GOT score events; event matches remain sparse and no production timing correction was supported.
- Regenerate the three imported GOT audio-transcription notations with the current pYIN pipeline and short meri/register-artifact filtering at 80 BPM; human-validated score targets remain unchanged.

- Export the play-along notation as a PNG using its selected notation layout and settings.

- Document notation metadata headers, multiline JSON quoting, metadata preservation and overrides, and CLI metadata options.
- Document sixteenth-note duration units, tempo-to-millisecond playback timing, rests, and breath-shortened note sounds.
- Document the Azuma-ryū recording comparison and its lead-in/window-metric limits, ten-recording diagnostics, supported-range edge tolerance, and remaining accuracy limits.
- Document desktop WAV/MP3 and MIDI CLI output, descriptive pYIN metric semantics and exit behavior, and deterministic MIDI track selection.
- Document bundled song metadata, title/version grouping, song-menu details, and catalog/school filters.
- Document numeric starting-volume prefixes, per-note fade/crescendo parsing and export, conversion behavior, and linear playback ramps.
- Document desktop notation-file playback, supported flute lengths, and the default 1.8 shaku length.
- Consolidate how-to and explanation pages into the plural Diátaxis folders and update their inbound links.

- Add Source Wiki how-to and repository-map pages, and replace the legacy architecture page with a current C4 system/context overview linked from the documentation index.

- Remove takes-storage explanations from the playback UI.
- Add a playback-toolbar toggle for take-management controls.
- Move the Piece Learning toggle and its active-only start-point control into the playback toolbar.
- Add long-press loop-point selection with endpoint highlighting.
- Remove Practice history, its session storage, and its daily/weekly goals.
- Add Piece Learning start-point selection and bounded mistake recovery with three target repeats and a five-second restart pause.
- Add a prerequisite-ordered beginner course with repeatable practice passages and local completion tracking; general lesson text is pending qualified teacher review.
- Distinguish saved-song file read errors from invalid song data in the Songs list.
- Reject MIDI notes whose rounded duration exceeds the supported millisecond range rather than narrowing them to invalid timing.
- Prevent slow prior song loads from replacing the most recently selected song and performance take.
- Honor leading source silence in Hero and Challenge machine playback for MIDI-derived songs.
- Join desktop microphone reads before allowing capture to restart.
- Add personal pitch targets and accepted ranges scoped by note, instrument length, and register.
- Improve short articulated audio transcription, including bounded recovery of brief stable low-RMS pYIN gaps, and check accent-resolved half-time tempo estimates.

- Wait for Android microphone reads to stop before releasing the recorder.

- Reject MIDI imports larger than 32 MiB to limit memory use.

- Documented original Kinko-style notation exercise fixtures and expected behavior, distinguishing app rules from source- and edition-dependent conventions.
- Reject malformed MIDI variable-length values and remove obsolete pitch-mapping state and parameters.
- Removed selectable tone mapping because all notation presets use the same pitch targets; saved notation settings now use the shared mapping.
- Experimental Interpretive playback now gently tapers sustained notes, reaching a one-third reduction at four whole notes while leaving whole-note-length sounds at full volume.
- All playback styles add a half-note phrase-end breath after more than three whole notes of net note duration; shorter rests subtract from the count and rests longer than a half note reset it. These pauses are included in guide and play-along timing and shown as thicker dotted lines.
- Move playback tone-generator selection into the Song settings popup.
- Prevent output-buffer latency from adding a silent delay after every Hero or Challenge note, preserving the selected tempo.
- Keep song playback controls visible on narrow screens by separating them from the title toolbar.
- Added Neutral and experimental Interpretive song rendering; the song-only expressive layer preserves focused playback, while corpus comparison keeps the unvalidated sound-model prototype out of playback.
- Stop Hero playback immediately on stop/navigation and release microphone resources directly during cleanup before cancelling the processing scope.
- Added multi-track MIDI regression coverage for independent note parsing across differently sized track chunks; existing bounds checks reject malformed cross-track events.
- Run tone generation alongside playback progress timing so note boundaries and visual progress advance together, including output latency.
- Reject MIDI files with SMPTE time division rather than silently interpreting their ticks as PPQ.
- Added project-local documentation and roadmap-execution skills and linked them from contributor guidance.
- Added Tozan notation support, including text conversion, register markers, duration and measure rendering, breath/ornament marks, and persisted notation settings.
- Expanded Chikuho notation rendering with core glyphs, register markers, proportional duration branches, measured rests, and breath/ornament marks; added a Myōan Taizan-ha preset and alternate number display.
- Improved MIDI-to-shakuhachi pitch mapping and added selectable school-specific tone mapping and fit recommendations.
- Improved audio transcription tempo use and pitch detection, reducing false candidates and isolated pitch excursions while adding measured timing, duration, and transient-filter tests.
- Hardened MIDI parsing by rejecting malformed track-boundary events, zero time division, unsupported formats, invalid format-0 track counts, and mismatches between declared and actual tracks.
- Put song settings in the page toolbar during selection and playback, made the popup scrollable, and applied the Android status-bar inset so app content stays clear of system icons.
- Bundled MIDI songs are converted into a serialized catalog at build time and loaded without runtime MIDI conversion. User-selected MIDI files continue to use the runtime import path.
- Atari guide-tone re-articulation now uses a reduced, eased pitch excursion without an artificial amplitude boost; this has automated signal tests but has not been compared by listening against reference performances.
- Added a standalone shared shakuhachi sound-model prototype with harmonic shaping, breath envelope, and smooth pitch transitions. It is not wired into playback or validated against recordings.
- Corrected Kinko meri playback to use the note's length-relative interval and gave uncalibrated Tozan meri notes an interval-based playback fallback.
- Added KSK-only U notation and measured Tsu-meri/U pitch targets, preserving Kinko's shared pitch behavior.
- Restored the Android launcher icon using the ShakuHero mark for adaptive and legacy launcher sizes.
- Unified meri and dai-meri pitch intervals across notation presets: one and two equal-tempered semitones below their base notes. Tozan calibrations remain optional overrides for meri/dai-meri and are still required for kari.
- Simplified MIDI import to fit lengths using shared pitch intervals instead of scoring equivalent school tone mappings.
- Updated GitHub Actions to use JDK 25, matching the Android Java compilation target.
- Release Android microphone capture resources when startup fails, preventing a failed `AudioRecord` from being held until a later retry.
- Stop the Android tone player's audio thread and release its track when the app closes; lazily restart it on the next playback request.
- Add a live notation-review editor for audio transcriptions and manual notation entry, and track a separate roadmap task for local song saving and sharing.
- Enforce the supported 40–120 BPM range for audio transcription config and CLI input; clamp automatically detected tempo estimates to that range.
- Show a live notation preview directly in the String input tab while preserving one-step song loading.
- Save MIDI- and notation-string imports under a user-entered title, filter the Songs list by bundled or user-created source, and delete manually saved songs.
- Share selected songs as lossless notation text with Android's native share chooser and desktop clipboard export.
- Preserve MIDI channel-volume and expression changes through playback and show dynamic changes in notation tremolo-line amplitude.
- Add persistent notation font and size controls, including Modern and Classic font choices and synchronized scaling across notation views.
- Preserve MIDI breath-controller, pitch-bend-range, and fine-tuning data; validate unsupported performance features in bundled MIDI while allowing user imports to skip unsupported events.
- Incorporate the June 2026 KSK beginner-guide lessons into Kinko exercise documentation, add source-based parser regression fixtures, and split verified implementation gaps into linked roadmap tasks.
- Parse Kinko 々 repeat marks as repeated note events and simulate their brief interruption without introducing an intermediate pitch.
- Remove the generated Atari pitch flourish and its unused strike-target mappings; notation marks for Atari remain separate.
- Add explicit Kinko source beat timing for note onsets/durations and downbeat, upbeat, and silent beat points; preserve it in song-text round-trips and use it for card display and playback.
- Preserve MIDI-converted event timing and derive Kinko-style beat points from MIDI meter and note attacks, including silent points and meter changes.
- Honor explicit breath marks by shortening the preceding sound without shifting the next written onset; timed rests and phrase-end pauses keep their separate timing.
- Reduce the contrast of silent Kinko beat-point triangles while preserving active beat-dot visibility.
- Add a persistent Song settings toggle to show or hide silent Kinko beat markers in static and dynamic notation layouts.
- Document pitch detector timestamps as monotonic milliseconds since detector creation, clarify cached-result timestamp behavior, and remove redundant clock fields.
- Treat every negative Android microphone read result as a capture failure, release the recorder, and allow capture to recover.
- Limit custom pitch calibration to Otsu and Kan; Dai-kan now uses standard targets with the scope shown in the tuner.
- Report unreadable saved-song files without discarding them, retain valid saves, and let learners copy the damaged file contents for recovery.
- Add selectable passage looping in Play Along and lower the guide tempo floor to 20 BPM for slow practice.
- Use monotonic time for playback, tuner calibration, and microphone progress so wall-clock changes do not disrupt active practice.
- Make microphone pitch matching repeat selected passage loops, including their final-note-to-first-note transition.
- Use the bundled Nagayama Kai typeface for Classic notation on Android and desktop; retain the default font for Modern notation.
- Keep bundled MIDI source files out of Android and desktop packages; ship the generated song catalog while preserving runtime user imports.
- Record, replay, mix, and delete local learner takes in Play Along, synchronizing guide playback to the take without changing its audio or the source score.
- Guard expected-note pitch transitions against reusing the previous buffered audio window.

- Honor `--disable-volume` during audio transcription so volume dynamics are skipped before note finalization.
- Add a local transcription regression using a speech-trimmed segment of the longer REIROH basic-scale recording; its audio fixture remains gitignored.

- Record provisional GOT audio-to-score passage offsets and validation limits.
- Add temporary GOT audio annotation UI with half-speed source playback and timed note, atari, and vibrato markers.
- Build the Android debug APK in GitHub Actions on master pushes, pull requests, and manual dispatch; upload it as a downloadable artifact.
- Use the shared local Android debug signing identity for trusted GitHub Actions APK builds without committing the keystore.

- Add deterministic tone-generator roundtrips for ten bundled MIDI tracks, disabling MIDI volume transcription and merging repeated identical notes before synthesis; cover repeated-note Atari articulation.
- Retire the redundant unscored Azuma recording tests. Remaining recording diagnostics use pYIN; GOT checks continue to compare against unchanged human-validated score targets, skip Lament, and report timing, note-count, and relative-pitch agreement.

- Correct strong-accent tempo aliases: the 180 BPM regression fixture had been estimated at 45 BPM; faster subdivision selection now estimates 182 BPM and separates it from the transcription's 120 BPM limit.

- Establish a deterministic held-out transcription baseline across ten bundled MIDI tracks; report and independently gate event F1/count, relative cents, duration, and onset error, with explicit fixture-skip behavior documented for the broader test matrix.
- Regenerate the three imported GOT audio-transcription notations with bounded stable low-RMS pYIN gap recovery at the player's 80 BPM default; keep human-validated bundled score targets unchanged. Lament remains excluded from score gating due to rain and thunder.
- Add distinct Kinko, Tozan, and KSK notation identities: Tozan maps RI to HA and supports U with Tozan register marks and vertical duration ticks; KSK defaults to Kinko dots and can use Tozan ticks.
- Preserve score-length sixteenth notes during atari-like pitch-excursion filtering by limiting the duration gate to the smaller of 80 ms or half a sixteenth; validate event counts for atari, short notes, rearticulation, vibrato, meri, register excursions, and transition ornaments.
- Report recording-tuning estimates from stable non-meri pYIN candidates; keep them diagnostic because applying calibration regressed GOT note-count quality.
- Refresh only the three imported GOT Audio Transcription notations from bundled recordings using pYIN at 80 BPM; keep human-validated targets unchanged.
- Correct stale documentation for pYIN stability, changing MIDI meters, Tozan/KSK notation input, and available practice controls.

- Correct the fourth note in the human GOT score for The Sun's Warm Embrace from RI to CHI; leave the generated Audio Transcription unchanged.

- Show an indeterminate progress bar while a GOT annotation recording is being prepared.

- Set the Android APK version to 1.0.
- Add external-review reference guides for MIDI conversion, notation systems and text syntax, notation-to-audio generation, and the offline pYIN transcription pipeline; clarify glyph-specific attack/breath tokens and that source Atari marks are not stored as a distinct parser event.
- Export repeated note pitches instead of the textual Atari marker and cap guide-tone vibrato at 20 cents.
- Reject the legacy `々` Atari marker during text notation import; repeated notes must be written as repeated pitch tokens.
- Align annotation note events and generated playback to the source recording by restoring trimmed leading silence as a REST timeline event.
- Show a synchronized spectrogram generated from the current sound-model notation beneath each recording spectrogram row in the GOT annotation editor.
- Add a shakuhachi-length selector, separate register and note controls, and note deletion that extends the previous timeline event.
- Add a copyable, event-indexed annotation report with note pitches, durations, and source timing.
- Reorganize the home screen into Play, Tools, and Settings, with a mode chooser for listening, training, play-along, challenge, and learning.
- Remove the Guided song-selection tab from practice modes; Learn remains available through the beginner course.
- Move String and File song imports out of practice-mode song selectors into Tools > Import, preserving notation previews, file-based transcription, shakuhachi length, and custom tuning range.
- Fix notation image export's infinite-height scroll crash while keeping complete notation visible in the preview.
- Hide performance takes and loop controls in Listen mode without changing the underlying song or saved takes.
- Keep Piece Learning enabled in Training mode and hide its on/off toggle while retaining the selected-note start action.
- Show action tooltips on desktop hover for navigation, icon-only song actions, and compact take/loop controls.
- Hide performance takes, loop controls, and the Piece Learning toggle in ordinary Play Along while preserving guide playback and pitch matching.
- Standardize screen headers around a shared arrow-and-title layout while preserving each page's back destination and contextual actions.
- Use the home screen's large, colorful icon-button treatment on the Play mode chooser and Tools screen.
- Show percentage progress while generating source-audio and sound-model spectrograms in the annotation editor.
- Let tuner users choose a notation preset for note labels without changing notation in other modes.
- Make Training mode follow note order without score-duration waits, skip rests, and keep near pitch misses on the expected note.

- Re-enable the Lament, Shadows, and Sun GOT transcription regressions with event-level score alignment and feature diagnostics; render comparisons at the pYIN-selected shakuhachi length.
- Preserve the full-note duration invariant when merging short measured pauses into volume-marked transcription events.
- Add an inclusive maximum-star filter to song selection; the default five-star limit shows all rated songs.
- Export songs as human-readable notation text from Copy and Share instead of the lossless JSON wrapper.
- Remove the unusable Save action from play screens and move Copy and Share into a song-actions menu beside Settings.
- Remove the tuner's selectable measured-pitch note; instrument pitch calibration now uses a fixed RO reference.
- Keep the tuner indicator at the top or bottom of the scale for pitches outside the selected instrument range.
- Replace the tuner's Start Recording button with the microphone toggle used in playback controls.
- Keep the annotation title and back action fixed while scrolling recording controls and timeline rows together.
- Bundle every text notation in the import resource folder as an imported song; human-validated GOT scores remain unchanged.
- Keep imported song catalogs compact with note-filter summaries and load full notation only when selected, avoiding startup crashes with large import collections.
- Save notation image exports directly to Pictures/Shaku Hero on Android instead of opening the system share chooser.
- Let users manually choose the shakuhachi length in annotation mode; the recording is re-transcribed at that length and generated tones/spectrograms are refreshed.
- Show an 80 BPM sixteenth-note grid across annotation spectrograms and note timelines, with stronger lines on beats.
- Overlay the GOT recording and generated sound model in a red/blue blended spectrogram, with the human-validated notation beneath the automatic transcription.
- Reduce the annotation comparison spectrogram to 80 dp and the human score lane to one compact line.
- Merge catalog and school filters into Folk songs, Modern, Chikuho, Kinko, Myoan, Tozan, and Other; classify Min'yo and traditionally attributed Japanese Popular Music Collection entries as Folk songs.
- Add a scrollable song-list index built from visible title initials, including kana, kanji, and digits, with faster letter jumps and consistent row spacing.
- Score Challenge notes by the duration played correctly instead of awarding full credit for a brief match near the end.
- Preserve note separations across silent gaps during audio transcription instead of extending the previous pitch through silence.
- Calculate Challenge note and rest accuracy using each event's actual playback duration, including measured durations and score timing.
- Preserve live detected-pitch feedback when Challenge progress updates arrive.
- Apply channel controller and pitch-bend changes to notes held by the sustain pedal until the pedal is released.
- Honor an explicitly selected shakuhachi length, score automatic inference against meri and non-meri pitch evidence, and report ambiguous length choices for review.
- Add a standalone desktop CLI prototype for screening local WAV, WAVE, and MP3 corpora and reviewing possible solo-shakuhachi candidates.
- Export selected songs and audio-derived transcriptions as MIDI, preserving measured or score-grid timing and supported MIDI expression.
- Show a Pause icon, tooltip, and accessibility label during playback countdown so the pending start can be canceled.
- Preserve import and beginner-course navigation origins and restore song payloads after activity recreation.
- Clarify Custom notation scope and keep shared font/size across Play Along preset changes and Challenge dynamic notation.
- Share notation text and error components, and make entry previews genuinely non-clickable.
- Share shakuhachi length, custom-range, and notation preset controls across Tuner, Play Along, and import.
- Make annotation, lesson-completion, and song-setting checkbox/switch labels toggle their controls as one accessible target.
- Share the countdown overlay and Tozan/KSK calibration dialog shell while retaining their distinct selectors and callbacks.
- Stack or wrap crowded controls on narrow screens and keep the main menu scrollable at enlarged text sizes.
- Make Challenge playback tests deterministic by injecting a test dispatcher and skipping the countdown delay.
- Add an experimental desktop solo-audio screening core with pinned YAMNet event scores, acoustic pitch evidence, and conservative uncertain outcomes.
- Add a batch screening CLI for local WAV/MP3 files with outcome filtering and a hash/path-keyed JSON manifest.
- Document that no rights-cleared, human-reviewed held-out screening corpus is established in-repo; thresholds and performance metrics remain unvalidated.
- Assess accompanied-recording transcription separately; current annotations do not justify source separation or polyphonic-support claims.
- Verify annotation timeline labels and edit/split/merge state transitions on Android 16 with TalkBack enabled.

- Add an optional local solo-versus-mixed shakuhachi recording classifier, explicit shakuhachi-presence guard, and limited held-out evaluation.
- Add San-ya, Asuka Reibo, and Taki Ochi as Taizan-ha solo recordings in the annotation tool.
- Expand the annotation spectrogram and overlay automatic and human notation in separate lanes.
- Add versioned annotation copy/paste with exact millisecond timing, selectable audio/generated playback, and 1/64-note boundary shifts.
