---

id: "imported-audio-annotation"
title: "Importing and validating local audio"
revision: 2
trailingNewlines: 0
---

# Importing and validating local audio

Tools > Import accepts WAV and MP3 audio. Selecting an audio file copies it locally and opens Audio annotation directly. The song selection list under Tools > Annotation offers **Resume draft** for the latest local draft. The source audio is kept in private app storage; it is not uploaded. Desktop keeps an original MP3 plus a decoded WAV for playback.

The editor shows a local-draft notice and source-duration mismatch warning when applicable. Generated events and acoustic pitch evidence remain distinct from reviewed timeline edits. A changed source duration protects the prior review and disables edits/export until the source is reimported. The reviewer can edit notes and boundaries, save/load the version-1 millisecond event text, and choose **Use reviewed result** to open the result in the existing play-mode flow. This action preserves measured note/rest timing but does not mark the result as ground truth. Exported annotation text labels local provenance as unverified.
