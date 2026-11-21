# MIDI Karaoke Player (Android Phone & Android TV)

A professional, high-performance **MIDI Karaoke Player** engineered for **Android Phones, Tablets, Foldables, and Android TV / TV boxes**. Built from the ground up using **Kotlin**, **Jetpack Compose**, **Material 3**, and **Media3 ExoPlayer**, featuring a **Cyberpunk Neon Dark Theme**, **4-Liner Rolling Lyrics Teleprompter** with **live letter-by-letter highlighting**, a **Karaoke Songbook Catalog with Reservation Queue**, and **full D-Pad remote control support**.

---

## 🌟 Key Features

### 1. 🎤 4-Liner Rolling Karaoke Teleprompter
- **4-Line Natural Viewport**: Shows 1 past line, 1 active singing line, and 2 incoming preview lines.
- **Letter-by-Letter Real-Time Highlighting**: Fluid horizontal linear gradient progress in sync with MIDI playback, matching the exact tempo and syllable duration.
- **Natural Sentence Consolidation**: Consolidates fragmented MIDI syllable events into natural lyrical phrases (*e.g., "TILA IBON KUNG LUMIPAT"*).
- **Transparent Stage**: Floats directly above full-screen looping video backgrounds with high-contrast text outlines for maximum readability.
- **Direct Line Seeking**: Tap or click any lyric line to jump playback directly to that verse.

### 2. 🎼 Native MIDI Synthesizer & SoundFont Support
- **Multi-Track Engine**: Full playback support for Standard MIDI Files (**SMF Format 0**, **SMF Format 1**, and **.KAR**).
- **Embedded Lyric Extraction**: Automatically detects and extracts synchronized lyric events (Meta Event `0x05` and `0x01`) and multi-track tempo maps (`0x51 Set Tempo`).
- **External .LRC Loader**: High-performance parser supporting multi-timestamp lines, Unicode encoding (Filipino/Tagalog, English, Spanish, CJK, etc.), and millisecond offset timing adjustments.
- **SoundFont Bank Manager (.sf2 / .sf3)**: Built-in Android EAS General MIDI synthesis, with one-tap import and switching of custom SoundFont instrument banks.
- **Master Gain Headroom**: Calibrated 0.85f ceiling to eliminate digital clipping across dense 16-channel polyphony.

### 3. 🎬 Full-Screen Video Backgrounds (BGV) & MP4 Karaoke
- **Looping Background Video**: Plays looping background MP4 videos behind lyrics while keeping MIDI synthesis as the primary audio.
- **MP4 Video Karaoke Support**: Play full MP4 karaoke videos directly from the songbook with audio decoders automatically enabled.
- **Ambient Vignette Fallback**: Elegant cyberpunk radial gradient vignette when no video is loaded.

### 4. 📚 Karaoke Songbook & Reservation Queue
- **Categorized Tabs**: **All Songs**, **Favorites**, **Recent History**, and **Queue (Reserved Songs)**.
- **Instant Search**: Real-time search across titles and artists.
- **Sorting Options**: Sort by Title (A-Z, Z-A), Artist, or Date Added.
- **Song Queueing**: Reserve upcoming songs; automatically pops and starts the next queued song upon song completion.
- **Persistent Catalog**: Stores song library metadata and queue in persistent JSON storage (`song_library.json`, `song_queue.json`).

### 5. 📺 Android TV D-Pad & Phone Touch Ergonomics
- **Dual Form Factor**:
  - **Phone Portrait & Landscape**: Touch scrubbing, compact ergonomics, and adaptive orientation layout.
  - **Android TV 1080p / 4K**: Wide 16:9 stage with large typography visible across the living room.
- **High-Visibility Focus Indicators**: Every interactive chip, button, and slider animates scale (`1.10x - 1.20x`) with a vibrant **Neon Cyan** glowing border on D-pad focus.
- **Initial Startup Focus**: Focus automatically defaults to the primary Play/Pause button on launch, ensuring immediate usability on remote-only TV setups.
- **Scrubber D-Pad Seeking**: Navigate D-pad focus to the scrubber slider and press **Left** (-5%) or **Right** (+5%) for smooth seeking.

### 6. 🛡️ Audio Focus, Lifecycle & Stability
- **Audio Focus Management**:
  - Pauses on permanent focus loss (e.g., Spotify, YouTube).
  - Pauses on incoming phone calls and automatically resumes when the call ends.
  - Smoothly ducks volume down to 25% during notification chimes and navigation prompts.
- **Noisy Audio Broadcast Receiver**: Automatically pauses playback if wired headphones are unplugged or a Bluetooth speaker disconnects (`ACTION_AUDIO_BECOMING_NOISY`).
- **Leak-Free Lifecycle Management**: Observes `Lifecycle.Event.ON_STOP` to pause synthesizers and video decoders when backgrounded, and cleans up all audio/video instances on `ON_DESTROY`.

---

## 🎮 Android TV Remote Control Mapping

| Remote Button | Key Code | Action |
|:---|:---|:---|
| **Play / Pause** | `KEYCODE_MEDIA_PLAY_PAUSE`, `KEYCODE_SPACE` | Toggle Play / Pause |
| **Play** | `KEYCODE_MEDIA_PLAY` | Start playback |
| **Pause** | `KEYCODE_MEDIA_PAUSE` | Pause playback |
| **Stop** | `KEYCODE_MEDIA_STOP` | Stop playback and return to start |
| **Next Track / Fast Forward** | `KEYCODE_MEDIA_NEXT`, `KEYCODE_MEDIA_FAST_FORWARD`, `KEYCODE_PAGE_DOWN` | Advance to next lyric line or play next queued song |
| **Previous Track / Rewind** | `KEYCODE_MEDIA_PREVIOUS`, `KEYCODE_MEDIA_REWIND`, `KEYCODE_PAGE_UP` | Jump to previous lyric line |
| **Menu / Guide / Bookmark** | `KEYCODE_MENU`, `KEYCODE_GUIDE`, `KEYCODE_BOOKMARK`, `KEYCODE_SEARCH` | Open **Songbook / Song Catalog Dialog** |
| **Red Button** | `KEYCODE_PROG_RED` | Open **Songbook** |
| **Blue Button** | `KEYCODE_PROG_BLUE` | Open **Songbook** |
| **Green Button** | `KEYCODE_PROG_GREEN` | Open **Background Video (BGV) Dialog** |
| **Yellow Button** | `KEYCODE_PROG_YELLOW` | Open **SoundFont Bank Dialog** |
| **Mute** | `KEYCODE_VOLUME_MUTE` | Toggle Audio Mute |
| **D-Pad Left / Right** | `KEYCODE_DPAD_LEFT` / `KEYCODE_DPAD_RIGHT` | Step Seek -5% / +5% (when scrubber slider is focused) |
| **D-Pad Center / Enter** | `KEYCODE_DPAD_CENTER`, `KEYCODE_ENTER` | Select / Activate focused item |

---

## 📁 Supported File Formats

| Category | Extensions | Description |
|:---|:---|:---|
| **Audio / MIDI** | `.mid`, `.midi`, `.kar` | Standard MIDI Files (Format 0, Format 1) with embedded lyrics |
| **Lyrics** | `.lrc` | Standard synchronized lyrics with timestamp tags and offset adjustment |
| **SoundFonts** | `.sf2`, `.sf3` | General MIDI sound banks for instrument sample synthesis |
| **Video Backgrounds** | `.mp4`, `.m4v`, `.webm`, `.mkv` | Looping background videos & full MP4 karaoke videos |

---

## 🏗️ Technical Architecture

```
com.example.midikaraokeplayer
├── library/
│   └── SongLibraryManager.kt       # Persistent JSON catalog, favorites, and queue management
├── lyrics/
│   ├── LyricsManager.kt           # Synchronization coordinator and active line resolver
│   ├── LrcParser.kt               # Standard .LRC parser with Unicode & multi-timestamp support
│   └── MidiLyricsExtractor.kt     # Embedded MIDI (Meta 0x05/0x01) & tempo map extractor
├── model/
│   ├── LyricsModel.kt             # LyricLine, LyricsData, LyricsSource models
│   ├── MidiFileMetadata.kt        # SMF Format 0/1/2 metadata models
│   ├── SongItem.kt                # Catalog song item, tabs, and sort models
│   ├── SoundFontInfo.kt           # SoundFont descriptor models
│   └── VideoBackgroundInfo.kt     # Video background descriptor models
├── player/
│   ├── MidiAudioPlayer.kt         # Native MIDI engine, Audio Focus, and Noisy receiver
│   └── SoundFontManager.kt        # SoundFont bank loader and validator
├── ui/
│   ├── component/
│   │   ├── BackgroundVideoDialog.kt    # BGV video picker, mute, and scrim controls
│   │   ├── KaraokeLyricLineView.kt     # Syllable/letter-by-letter live highlight renderer
│   │   ├── KaraokeRollingLyricsView.kt # 4-line fixed rolling stage teleprompter
│   │   ├── LyricsDialog.kt             # LRC loader and offset +/- fine tuner
│   │   └── SongLibraryDialog.kt        # Full-featured Songbook and Queue dialog
│   ├── theme/
│   │   ├── Color.kt               # Cyberpunk palette (Neon Cyan, Pink, Purple, Dark Bg)
│   │   └── Theme.kt               # Material 3 theme configuration
│   └── KaraokeScreen.kt           # Master adaptive screen (Portrait, Landscape, TV)
├── util/
│   ├── MidiFileHelper.kt          # SAF document picker and MThd header validator
│   └── VideoFileHelper.kt         # SAF video metadata resolver
└── MainActivity.kt                # Edge-to-edge Activity entry point
```

---

## 🚀 Building & Running

### Requirements
- **Android Studio**: Ladybug (2024.2.1+) or newer
- **JDK**: Version 17 or higher
- **Android SDK**: `compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`
- **Gradle**: Gradle 8.13+ with Android Gradle Plugin 8.9+

### Build via Command Line
```bash
# Debug APK
./gradlew assembleDebug

# Run unit tests
./gradlew test
```

---

## 📜 Development Phases Completed
- [x] **Phase 1**: Project Setup, Edge-to-Edge & Modern Android Architecture
- [x] **Phase 2**: Cyberpunk Karaoke Dark UI Design System
- [x] **Phase 3**: Storage Access Framework (SAF) & MIDI Header Validation
- [x] **Phase 4**: Native Android MIDI Synthesizer Engine & Position Tracking
- [x] **Phase 5**: Custom General MIDI SoundFont Bank Manager (.sf2 / .sf3)
- [x] **Phase 6**: Full-Screen Looping Background Video (BGV) System
- [x] **Phase 7**: Real-Time Synchronized Lyrics (.lrc & embedded MIDI)
- [x] **Phase 8**: 4-Liner Rolling Karaoke Teleprompter & Live Syllable Highlighting
- [x] **Phase 9**: Karaoke Songbook Catalog, Search, Favorites & Reservation Queue
- [x] **Phase 10**: Android TV D-Pad Navigation & Phone Touch Controls
- [x] **Phase 11**: Playback Stability, System Audio Focus & Lifecycle Management
- [x] **Phase 12**: Final Polish, Code Optimization & Master Documentation
