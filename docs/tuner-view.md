# Tuner view

## Layout

The screen is split into 2 columns.

On the left, the user settings.
On the right the scale.

### User settings

* Shakuhachi length (in shaku)
* Register (one of otsu / kan / daikan)
* Start/stop recording button
* The status messages

### The scale

A vertical scale of the notes with the bottom note is the RO.
The scale is a line with ticks at each of the semi-tones.
Only the semi-tones corresponding to RO / TSU / RE / CHI / RI / RO' have their corresponding labels and the tick highlighted.

When playing, the detected pitch will be displayed as a longer horizontal tick moving up and down on the scale called the pitch mark.
The pitch mark can do at most 1/2 tone under RO and 1/2 tone over RO'.
The color of the pitch changes from red to green, depending on how-far it is from a semi-tone (not only the main notes of the shakuhachi).
When the pitch mark is closer than 1/2 tone from one of RO / TSU / RE / CHI / RI / RO' that label color matches the color label of the pitch mark.

At the bottom of the scale, the following information is diplayed (In this section, meri/dai meri notes are also considered):

* Upper note: The name of the note with a higher or equal pitch to the current sound and it's frequency
* Current note: The current name and frequency of the note of the detected pitch
* Lower note: The name of the note with a lower or equal pitch to the current sound and it's frequency
