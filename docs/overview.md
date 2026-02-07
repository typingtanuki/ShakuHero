# ShakuHero

## Technical Target

This project is a KMP (Kotlin Multiplatform) application with 3 targets:

* **Linux** - Desktop application for development and testing
* **Android** - Mobile application with full microphone access
* **iOS** - iOS application with native audio integration

## Description

ShakuHero is a comprehensive training application for Shakuhachi (Japanese bamboo flute) players. The app provides two main training modes to help users improve their pitch accuracy and learn songs.

## Features

### Tuner Mode

A real-time pitch detection and tuning assistant with the following capabilities:

**Configuration Options:**
* **Shakuhachi Length Selection**
  * 1.3 Shaku
  * 1.4 Shaku
  * 1.5 Shaku
  * 1.6 Shaku
  * 1.7 Shaku
  * 1.8 Shaku
  * 1.9 Shaku
  * 2.0 Shaku
  * 2.1 Shaku
  * 2.3 Shaku
  * 2.4 Shaku
  * 2.6 Shaku
  * 2.8 Shaku

* **Register Selection**
  * Otsu (乙) - Standard register
  * Kan (甲) - Higher register
  * Dai Kan (大甲) - Highest register

**Real-time Feedback:**
* **Pitch Detection** - Shows the detected musical note and frequency
* **Visual Indicators** - Color-coded feedback:
  * 🟢 Green: Perfect pitch match
  * 🟡 Yellow: Close to target
  * 🔴 Red: Off target
* **Target Notes** - Displays the expected pitch for the selected configuration
* **Frequency Display** - Shows both detected and target frequencies in Hz

**Audio Processing:**
* 44100Hz sample rate
* 16-bit mono audio capture
* Autocorrelation-based pitch detection
* Real-time audio analysis

### Hero Mode

An interactive song player that helps users learn and practice Shakuhachi songs by matching pitches.

**Song Selection:**
* **Song Library** - Collection of traditional and practice songs
* **Song Details** - Title, description, difficulty rating, and notation preview
* **Difficulty Levels** - 1-5 star rating system
* **Song Categories** - Traditional honkyoku vs. practice exercises

**Song Notation:**
* Uses authentic Japanese characters: ロ(Ro), ツ(Tsu), レ(Re), チ(Chi), リ(Ri), メ(Re Meru)
* Register changes marked with: 乙(Otsu), 甲(Kan), 大甲(Dai Kan)
* Example: `ロツレチリロ乙ツ甲レ大甲チ乙リ甲`

**Gameplay Mechanics:**
* **Note-by-Note Progression** - Advance by playing correct pitches
* **Real-time Pitch Matching** - Detects when you hit the target note
* **Visual Feedback** - Same color-coded system as Tuner mode
* **Progress Tracking** - Shows current position and total completion
* **Register Awareness** - Handles register changes automatically

**Features:**
* No tempo or timing requirements - focus on pitch accuracy
* Immediate advancement when correct pitch is detected
* Visual indication of current target note
* Song completion celebration

## Technical Implementation

### Architecture
* **Kotlin Multiplatform** - Shared codebase for all platforms
* **Jetpack Compose** - Modern declarative UI
* **MVVM Pattern** - Separation of concerns with ViewModels
* **Coroutines & Flow** - Reactive programming for real-time updates
* **Dependency Injection** - Platform-specific implementations

### Audio System
* **Cross-platform Interface** - Unified API for microphone access
* **Platform Implementations:**
  * Android: `AudioRecord` API
  * iOS: `AVAudioEngine` framework
  * Desktop: `javax.sound.sampled` (Java Sound API)
* **Pitch Detection** - Autocorrelation algorithm
* **Permission Handling** - Proper microphone permission requests

### Data Model
* **Shakuhachi Pitch Database** - Complete mapping of all lengths and registers
* **Song Database** - Collection of traditional and practice songs
* **Notation Parser** - Converts Japanese characters to playable notes

## User Experience

### Navigation
* **Main Menu** - Access both Tuner and Hero modes
* **Intuitive UI** - Clear visual hierarchy and feedback
* **Responsive Design** - Works on phones, tablets, and desktops
* **Theme Support** - Light and dark mode

### Accessibility
* **Visual Feedback** - Color-coded indicators for pitch accuracy
* **Clear Instructions** - Help text and tooltips
* **Progress Indicators** - Shows advancement through songs

## Future Enhancements

* **Song Editor** - Create and share custom songs
* **Recording Feature** - Record and playback practice sessions
* **Metronome** - Optional timing assistance
* **Tuning History** - Track progress over time
* **Social Features** - Share achievements and progress

## Platform-Specific Notes

### Android
* Requires `RECORD_AUDIO` permission
* Handles runtime permission requests
* Optimized for various screen sizes

### iOS
* Includes `NSMicrophoneUsageDescription` in Info.plist
* Native audio session management
* Proper background audio handling

### Linux/Desktop
* Uses Java Sound API for microphone access
* Full feature parity for testing
* No special permissions required

## Development Status

✅ **Completed Features:**
- Tuner mode with real-time pitch detection
- Hero mode with song playback
- Cross-platform audio capture
- Complete UI/UX implementation
- Song database with notation parser
- Register change handling

🚧 **In Progress:**
- Advanced song editor
- Recording functionality
- Social sharing features

📋 **Planned:**
- Metronome integration
- Tuning history tracking
- Custom song sharing
