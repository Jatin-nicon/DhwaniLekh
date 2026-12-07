# DhwaniLekh (ध्वनिलेख) — Complete Project Guide

Welcome to the complete, head-to-toe reference for **DhwaniLekh** — a free, open-source, 100% local-first voice-to-text dictation suite for **Windows Desktop** and **Android**.

---

## 1. What Is DhwaniLekh?

*Dhwani* (ध्वनि) means **voice/sound** and *Lekh* (लेख) means **writing/script**.

DhwaniLekh gives you a Wispr Flow-style dictation experience without cloud uploads, telemetry, subscriptions, or usage limits:
- **100% On-Device Speech Recognition**: Uses quantized Whisper models locally on Windows (`faster-whisper`) and Android (`sherpa-onnx`).
- **Floating Status Pill**: Compact, non-focus-stealing capsule showing when the microphone is idle, listening (with live audio waveform bars), transcribing, or finished.
- **Spoken Punctuation & Cleanup**: Turns spoken phrases like *"comma"*, *"period"*, *"question mark"*, and *"new line"* into formatted text automatically.
- **No-Code End-User Downloads**: Available as a standalone Windows installer/portable `.exe` (no Python required) and an Android `.apk`.

---

## 2. Quickstart for End Users (No Coding Required)

### Windows Desktop App (`DhwaniLekh.exe`)
1. Download **`DhwaniLekh-Setup-<version>-windows-x64.exe`** (installer) or **`DhwaniLekh-<version>-windows-x64-portable.zip`** (portable) from [GitHub Releases](https://github.com/Jatin-nicon/DhwaniLekh/releases).
2. Launch **DhwaniLekh** (no Python installation needed).
3. Look at the bottom center of your screen for the slim floating pill:
   - **Compact resting pill**: DhwaniLekh is running and idle.
   - **Hover over the pill**: Smoothly expands to show `Ready • CTRL + SPACE` and a red **`×`** close button on the right.
   - **Press `Ctrl + Space` (or click the pill)**: Turns red with a pulsing dot, `"Listening"`, and 7 live microphone waveform bars.
   - **Speak naturally**, then press `Ctrl + Space` (or click the pill) again: Shows `"Transcribing..."`, formats your text, pastes it straight into your active app (`Ctrl + V`), flashes `"Pasted!"`, and collapses back.
   - **Right-click the pill**: Quick menu with *Start / Stop Listening*, *Reset Position*, *Open Settings Folder*, and *Quit DhwaniLekh*.
4. **First-Run Model Download**: On your very first dictation, DhwaniLekh downloads the `base` Whisper model (~140 MB) into your local Hugging Face cache. Every run afterward is instant and works completely offline.

### Android App (`DhwaniLekh.apk`)
1. Download **`DhwaniLekh-<version>-android.apk`** from [GitHub Releases](https://github.com/Jatin-nicon/DhwaniLekh/releases) and install it.
2. Open **DhwaniLekh** and grant the setup items:
   - **Microphone** (`RECORD_AUDIO`)
   - **Floating Overlay** (`Display over other apps`)
   - **Notifications** (keeps the background mic service alive)
   - **Auto-Show & Direct Paste** (Accessibility service — shows the pill only when a text field is focused and pastes directly into it)
   - *Android 13+ note*: if Android shows **"App was denied access"**, tap **Open App Info** inside DhwaniLekh → **`⋮`** (top-right) → **Allow restricted settings**, then enable Overlay and Accessibility.
3. Choose an offline Whisper model (*Tiny English ~112 MB*, *Tiny Multilingual ~110 MB*, or *Base English ~198 MB*) and tap **Download Offline Model** once.
4. Tap **Start Floating Pill** — switch to any app (WhatsApp, Gmail, Chrome, Notes). Whenever you tap a text box, the floating pill appears automatically; tap it to speak, tap again to transcribe offline and paste directly into the field!
5. **To close the pill on Android**: Long-press the pill to expand it and tap **`×`**, tap **Stop Pill** in the notification, or tap **Stop Floating Pill** inside the app.

---

## 3. Running From Python Source (Developers)

```powershell
git clone https://github.com/Jatin-nicon/DhwaniLekh.git
cd DhwaniLekh

python -m venv .venv
.\.venv\Scripts\activate      # Windows
# source .venv/bin/activate   # Linux / macOS

pip install -e ".[dev]"
python run.py                 # or: python -m dhwanilekh, or start_dhwanilekh.bat
```

---

## 4. Configuration Reference (`settings.json`)

- **When running from source**: `./settings.json` in the project root.
- **When running standalone `.exe`**: `%APPDATA%\DhwaniLekh\settings.json` (or place a `settings.json` right next to `DhwaniLekh.exe` for portable mode). Logs are written to `%APPDATA%\DhwaniLekh\dhwanilekh.log`.

| Key | Type | Default | Options / Description |
|---|---|---|---|
| `hotkey` | `string` | `"ctrl+space"` | Global toggle hotkey (e.g., `"ctrl+alt+d"`, `"f8"`, `"ctrl+shift+space"`). |
| `model_size` | `string` | `"base"` | `"tiny"` (fastest), `"base"` (balanced), `"small"`, `"medium"`, `"large-v3"` (most accurate). |
| `compute_type` | `string` | `"int8"` | `"int8"` (fastest on CPU), `"float16"` (GPU), `"float32"`. |
| `sample_rate` | `integer` | `16000` | Microphone sampling rate in Hz (Whisper expects 16,000 Hz). |
| `language` | `string \| null` | `"en"` | ISO code (`"en"`, `"hi"`, `"es"`, `"fr"`, etc.) or `null` for auto-detection. |
| `paste_mode` | `string` | `"clipboard"` | `"clipboard"` (fast `Ctrl+V` paste, Unicode-safe) or `"typing"` (simulated keystrokes). |
| `speak_status` | `boolean` | `true` | Enable/disable `pyttsx3` spoken status announcements. |
| `show_overlay` | `boolean` | `true` | Show the always-on-top floating status pill overlay. |
| `overlay_position` | `string` | `"bottom"` | Initial dock edge: `"bottom"` or `"top"` (you can also drag the pill anywhere). |

---

## 5. Spoken Punctuation & Text Cleanup

Both Windows (`TextCleaner` in `cleaner.py`) and Android (`TextCleaner.kt`) apply the same normalization pipeline:

| Spoken Phrase (Case-Insensitive) | Replaced With | Example |
|---|---|---|
| `comma` | `,` | `"hello comma world"` → `"Hello, world."` |
| `period` / `full stop` | `.` | `"done period"` → `"Done."` |
| `question mark` | `?` | `"how are you question mark"` → `"How are you?"` |
| `exclamation mark` | `!` | `"great job exclamation mark"` → `"Great job!"` |
| `colon` | `:` | `"items colon one"` → `"Items: one."` |
| `semicolon` | `;` | `"wait semicolon go"` → `"Wait; go."` |
| `new line` / `next line` | `\n` | `"hi comma new line thanks"` → `"Hi,\nThanks."` |
| `new paragraph` | `\n\n` | Inserts a blank line and capitalizes the next sentence. |

Additional automatic rules:
- Strips spaces before punctuation (`"hello ,"` → `"hello,"`) and ensures a space after punctuation.
- Capitalizes the first character, the character after `.`, `!`, `?`, and the start of every new line.
- Appends a trailing `.` if the text ends with a letter or digit.

---

## 6. Repository Map (Every File Explained)

```text
DhwaniLekh/
├── .github/
│   ├── ISSUE_TEMPLATE/         # Bug report & feature request forms
│   ├── workflows/
│   │   ├── ci.yml              # Runs flake8 + pytest on Windows (Python 3.10-3.12)
│   │   └── release.yml         # Builds Windows EXE/ZIP + Android APK on v* tags
│   └── PULL_REQUEST_TEMPLATE.md
├── android/                    # Native Kotlin Android app
│   ├── app/build.gradle.kts    # AGP 9.5.3, auto-fetches sherpa-onnx 2.0.3 AAR
│   └── app/src/main/java/com/dhwanilekh/app/
│       ├── MainActivity.kt         # Permissions, model download UI, pill toggle
│       ├── FloatingPillService.kt  # Foreground mic service & clipboard injection
│       ├── FloatingPillView.kt     # Animated pill canvas + live waveform
│       ├── AudioCapture.kt         # 16 kHz AudioRecord + RMS calculator
│       ├── WhisperEngine.kt        # sherpa-onnx OfflineRecognizer wrapper
│       ├── ModelManager.kt         # .tar.bz2 Whisper model downloader/extractor
│       └── TextCleaner.kt          # Kotlin port of TextCleaner
├── assets/
│   └── dhwanilekh.ico          # Multi-resolution Windows app icon
├── docs/                       # GitHub Pages site + markdown guides
│   ├── index.html              # GitHub Pages interactive documentation site
│   ├── GUIDE.md                # This complete reference guide
│   ├── ARCHITECTURE.md         # System design & concurrency model
│   ├── COMPARISON.md           # Feature matrix vs Wispr Flow & alternatives
│   ├── ROADMAP.md              # Planned milestones
│   └── comparison.html         # Visual comparison page
├── packaging/
│   ├── dhwanilekh.spec         # PyInstaller --onedir windowed build spec
│   ├── generate_icon.py        # Pure-stdlib .ico generator
│   └── installer.iss           # Inno Setup 6 Windows installer script
├── scripts/
│   └── build_windows.ps1       # Builds DhwaniLekh.exe, portable ZIP & Setup.exe
├── src/dhwanilekh/             # Core Python package
│   ├── __init__.py             # Version & lazy exports
│   ├── __main__.py             # `python -m dhwanilekh` entrypoint
│   ├── app.py                  # DhwaniLekhApp coordinator & stdio fallback
│   ├── audio.py                # sounddevice capture + RMS levels
│   ├── cleaner.py              # Text normalization & spoken punctuation
│   ├── config.py               # Config dataclass & frozen path resolution
│   ├── feedback.py             # Non-blocking TTS queue
│   ├── injector.py             # Clipboard & typing text insertion
│   ├── overlay.py              # Smooth 60 FPS Tkinter floating pill
│   └── transcriber.py          # faster-whisper wrapper
├── tests/                      # Python unit test suite (15 tests)
├── pyproject.toml              # PEP 621 package metadata & pytest config
├── requirements.txt            # Core Python dependencies
├── requirements-dev.txt        # Lint/test dependencies
├── run.py                      # Direct launcher (`python run.py`)
├── settings.example.json       # Reference configuration template
└── start_dhwanilekh.bat        # Windows double-click venv launcher
```

---

## 7. Testing, Packaging & Release Workflow

### Running Tests
```powershell
# Python unit tests (15 tests)
$env:PYTHONPATH = "src"
.\.venv\Scripts\python.exe -m unittest discover -s tests -v

# Android unit tests (5 tests)
cd android
.\gradlew.bat testDebugUnitTest
```

### Building Distributables Locally
```powershell
# Windows standalone .exe + portable .zip (+ Setup.exe if Inno Setup is installed)
.\scripts\build_windows.ps1 -Version "0.1.0"

# Android signed release APK
cd android
.\gradlew.bat assembleRelease
```

### Versioning & Automated GitHub Releases
DhwaniLekh follows **Semantic Versioning** (`MAJOR.MINOR.PATCH`, e.g., `0.1.0`):
- **MAJOR**: Breaking changes or major milestone (`1.0.0`).
- **MINOR**: New backwards-compatible features (`0.2.0`).
- **PATCH**: Bug fixes and polish (`0.1.1`).

Pushing a tag starting with `v` (`git tag v0.2.0 && git push origin v0.2.0`) triggers [`.github/workflows/release.yml`](../.github/workflows/release.yml) to build and attach `DhwaniLekh-Setup-<ver>-windows-x64.exe`, `DhwaniLekh-<ver>-windows-x64-portable.zip`, and `DhwaniLekh-<ver>-android.apk` directly to GitHub Releases.

---

## 8. Troubleshooting & FAQ

- **Hotkey doesn't work inside an Administrator window (e.g., Task Manager / Admin terminal)**: Windows blocks non-elevated keyboard hooks from receiving keys from elevated windows. Run DhwaniLekh as Administrator or click the floating pill directly.
- **First transcription pauses for several seconds**: `faster-whisper` is downloading the Whisper model weights (~140 MB for `base`) or loading them into memory (`Loading model...` on the pill). Subsequent dictations are fast.
- **Terminal app doesn't accept `Ctrl+V`**: Set `"paste_mode": "typing"` in `settings.json` to simulate keystrokes instead of clipboard paste.
- **Where are Windows logs?**: Check `%APPDATA%\DhwaniLekh\dhwanilekh.log` (or right-click the pill → **Open Settings Folder**).
- **Privacy guarantee**: Zero audio, keystrokes, or transcripts are sent to any server. Network is only used once when downloading Whisper model weights from Hugging Face (Windows) or `sherpa-onnx` GitHub Releases (Android).
