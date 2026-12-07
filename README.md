<div align="center">

# 🎙️ DhwaniLekh (ध्वनिलेख)

### *Fast, Local-First, Privacy-Focused Voice-to-Text Dictation for Your Desktop*

[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](https://opensource.org/licenses/MIT)
[![Python 3.9+](https://img.shields.io/badge/python-3.9+-blue.svg)](https://www.python.org/downloads/)
[![PRs Welcome](https://img.shields.io/badge/PRs-welcome-brightgreen.svg)](CONTRIBUTING.md)
[![Status: MVP](https://img.shields.io/badge/status-active%20development-orange.svg)](docs/ROADMAP.md)

[Features](#-features) •
[Quickstart](#-quickstart) •
[Usage](#-usage) •
[Configuration](#-configuration) •
[Documentation](https://jatin-nicon.github.io/DhwaniLekh/) •
[Roadmap](#-roadmap) •
[Contributing](#-contributing)

</div>

---

## 💡 What is DhwaniLekh?

**DhwaniLekh** (*Dhwani* = Voice / Sound, *Lekh* = Writing / Script) is a free, open-source, system-wide desktop dictation tool inspired by apps like Wispr Flow and Superwhisper. 

Instead of routing your personal voice data to expensive cloud APIs or locking you into monthly subscriptions, DhwaniLekh runs **100% locally on your computer** using state-of-the-art quantized Whisper neural models via `faster-whisper`.

Press a global hotkey from inside **any application**—Slack, Word, Visual Studio Code, Chrome, Notion, or your terminal—speak naturally, and watch your words appear in your active text box.

---

## ✨ Features

- 🔒 **100% Local & Private**: No audio or text ever leaves your machine. Full offline capabilities with zero telemetry.
- ⚡ **Lightning-Fast Inference**: Uses `faster-whisper` (CTranslate2) with `int8` quantization for smooth, low-latency CPU transcription.
- ⌨️ **System-Wide Universal Paste**: Works in any app or text field via clipboard paste or simulated keystrokes.
- 🗣️ **Spoken Punctuation**: Automatically converts spoken commands like *"comma"*, *"period"*, *"question mark"*, and *"new line"* into standard punctuation.
- 🔄 **Smart Capitalization & Normalization**: Capitalizes start of sentences, trims redundant spaces, and formats text cleanly.
- 🔊 **Voice & Audio Feedback**: Optional spoken audio notifications let you know when recording starts, transcribes, and completes.
- 💊 **Floating Status Pill (Wispr Flow Style)**: Always-on-top, non-focus-stealing pill showing **Ready**, **Listening** (with live microphone waveform), **Transcribing**, and **Pasted!** states.
- 🎛️ **Extensible & Configurable**: Easily tweak hotkeys, Whisper model sizes (`tiny`, `base`, `small`, `medium`), language, and typing modes.
- 💸 **Forever Free & Open Source**: Licensed under MIT. No credits, no subscriptions, no rate limits.

---

## 🚀 Quickstart

### Option 1: Standalone Windows App (No Python Required)

Anyone can run DhwaniLekh without installing Python:

1. Download the latest release from **[GitHub Releases](https://github.com/Jatin-nicon/DhwaniLekh/releases)**:
   - **`DhwaniLekh-Setup-...-windows-x64.exe`** *(Recommended Windows Installer)*, **or**
   - **`DhwaniLekh-...-windows-x64-portable.zip`** *(Extract and double-click `DhwaniLekh.exe`)*.
2. Launch **DhwaniLekh** — the floating status pill appears automatically at the bottom center of your screen.
3. Right-click the pill anytime to open your settings folder (`settings.json`) or quit.

> **Building the standalone `.exe` yourself (Windows):**
> ```powershell
> pip install -e ".[build]"
> .\scripts\build_windows.ps1
> ```
> Outputs `dist\DhwaniLekh\DhwaniLekh.exe` and `dist\DhwaniLekh-0.1.0-windows-x64-portable.zip`.

---

### Option 2: Android App (`.apk`, Offline Whisper + Floating Pill)

1. Download **`DhwaniLekh-...-android.apk`** from **[GitHub Releases](https://github.com/Jatin-nicon/DhwaniLekh/releases)** and install it on your Android device.
2. Open **DhwaniLekh**, grant **Microphone**, **Display over other apps**, **Notifications**, and **Auto-Show & Direct Paste (Accessibility)**, then tap **Download Offline Model** once (e.g., *Tiny English ~112 MB*).
   - *Android 13+ Restricted Settings note*: If Android shows *"App was denied access"*, tap **Open App Info** in DhwaniLekh → tap **`⋮`** (top-right) → **Allow restricted settings**, then come back and enable **Floating Overlay** and **Auto-Show & Direct Paste**.
3. Tap **Start Floating Pill** — the pill automatically appears only when a text box is focused, and pastes your spoken text directly inside the active field! (Long-press the pill to expand and tap `×` to close, or tap **Stop Pill** in the notification.)

> **Building the `.apk` from source:**
> ```powershell
> cd android
> .\gradlew.bat assembleRelease
> ```

---

### Option 3: Run From Source (Python 3.9+)

#### Prerequisites

- **Python 3.9+** (Python 3.10, 3.11, or 3.12 recommended)
- **Git**
- A working microphone

#### Installation

1. **Clone the repository:**
   ```bash
   git clone https://github.com/Jatin-nicon/DhwaniLekh.git
   cd DhwaniLekh
   ```

2. **Set up a virtual environment:**
   ```bash
   # On Windows
   python -m venv .venv
   .\.venv\Scripts\activate

   # On Linux / macOS
   python3 -m venv .venv
   source .venv/bin/activate
   ```

3. **Install dependencies:**
   ```bash
   pip install -e .
   ```

4. **Launch DhwaniLekh:**
   ```bash
   python run.py
   ```
   *(On Windows, you can also double-click `start_dhwanilekh.bat`)*

> **Note**: On the very first run, DhwaniLekh will automatically download the lightweight Whisper model (approx. 140MB for the `base` model). Subsequent starts will load immediately from your local cache.

---

## 🎯 Usage

1. **Start DhwaniLekh**: Launch `DhwaniLekh.exe` (or run `python run.py`). A slim, unobtrusive floating pill appears at the bottom center of your screen (hover over it to expand and see `Ready • CTRL + SPACE` and the `×` close button).
2. **Focus any window**: Click into any text field or application (e.g., Notepad, VS Code, Slack, WhatsApp, Browser).
3. **Trigger recording**: Press <kbd>Ctrl</kbd> + <kbd>Space</kbd> (or click the floating pill). The pill expands with a pulsing red dot and live audio waveform bars showing **"Listening"**.
4. **Speak**: Talk naturally. You can speak punctuation:
   - *"Hello comma how are you question mark"* ➔ `Hello, how are you?`
   - *"Please see the following new line item one period"* ➔ `Please see the following` <br> `Item one.`
5. **Paste**: Press <kbd>Ctrl</kbd> + <kbd>Space</kbd> again (or click the pill). DhwaniLekh shows **"Transcribing..."**, formats the text, types it into your active cursor position, flashes **"Pasted!"**, and collapses back to its compact resting pill.
6. **Close**: Hover over the pill and click the **`×`** button on the right (or right-click the pill ➔ **Quit DhwaniLekh**).

---

## ⚙️ Configuration

DhwaniLekh stores its configuration in `settings.json` in the root directory. It is automatically created on first launch if it does not exist:

```json
{
  "hotkey": "ctrl+space",
  "model_size": "base",
  "compute_type": "int8",
  "sample_rate": 16000,
  "language": "en",
  "paste_mode": "clipboard",
  "speak_status": true,
  "show_overlay": true,
  "overlay_position": "bottom"
}
```

### Configuration Options

| Option | Type | Default | Description |
|---|---|---|---|
| `hotkey` | string | `"ctrl+space"` | Global hotkey combo to toggle dictation (e.g., `"ctrl+alt+d"`, `"f8"`). |
| `model_size` | string | `"base"` | Whisper model size: `"tiny"`, `"base"`, `"small"`, `"medium"`, or `"large-v3"`. |
| `compute_type` | string | `"int8"` | Inference precision: `"int8"` (fastest on CPU), `"float16"` (recommended for GPU), or `"float32"`. |
| `sample_rate` | integer | `16000` | Audio sampling frequency (Whisper natively operates at 16,000 Hz). |
| `language` | string / null | `"en"` | Language code (e.g., `"en"`, `"hi"`, `"es"`, `"fr"`). Set to `null` for automatic language detection. |
| `paste_mode` | string | `"clipboard"` | `"clipboard"` (fast paste via simulated Ctrl+V) or `"typing"` (character-by-character typing). |
| `speak_status` | boolean | `true` | Whether to announce recording status via text-to-speech. |
| `show_overlay` | boolean | `true` | Show the always-on-top floating status pill overlay. |
| `overlay_position` | string | `"bottom"` | Default screen dock position for the pill (`"bottom"` or `"top"`). You can also drag it anywhere. |

---

## 🧠 Architecture

```
User Hotkey (Ctrl+Space)
          │
          ▼
┌──────────────────┐
│  AudioRecorder   │ ──► Streams microphone audio via sounddevice (16kHz)
└──────────────────┘
          │
          ▼
┌──────────────────┐
│   Transcriber    │ ──► On-device STT with faster-whisper (VAD enabled)
└──────────────────┘
          │
          ▼
┌──────────────────┐
│   TextCleaner    │ ──► Replaces spoken punctuation & normalizes casing
└──────────────────┘
          │
          ▼
┌──────────────────┐
│   TextInjector   │ ──► Copies to clipboard & triggers Ctrl+V in active app
└──────────────────┘
```

For an in-depth breakdown of module interactions and threading design, see [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

---

## 📂 Project Structure

```
DhwaniLekh/
├── .github/
│   ├── ISSUE_TEMPLATE/       # Bug report & feature request templates
│   ├── workflows/            # CI & Release workflows (Windows & Android)
│   └── PULL_REQUEST_TEMPLATE.md
├── android/                  # Native Android app (Kotlin + sherpa-onnx Whisper)
│   └── app/src/main/java/com/dhwanilekh/app/
├── assets/
│   └── dhwanilekh.ico        # Windows application icon
├── docs/
│   ├── index.html            # GitHub Pages interactive documentation site
│   ├── GUIDE.md              # Complete head-to-toe project guide
│   ├── ARCHITECTURE.md       # Technical design and pipeline details
│   ├── COMPARISON.md         # DhwaniLekh vs Wispr Flow & alternatives
│   ├── ROADMAP.md            # Upcoming milestones and features
│   └── comparison.html       # Interactive comparison page
├── packaging/
│   ├── dhwanilekh.spec       # PyInstaller standalone app configuration
│   ├── generate_icon.py      # Generates multi-resolution .ico asset
│   └── installer.iss         # Inno Setup Windows installer script
├── scripts/
│   └── build_windows.ps1     # One-command Windows .exe & ZIP builder
├── src/
│   └── dhwanilekh/
│       ├── __init__.py       # Package definition
│       ├── __main__.py       # Module entrypoint (`python -m dhwanilekh`)
│       ├── app.py            # Main application coordinator
│       ├── audio.py          # Sounddevice microphone recorder
│       ├── cleaner.py        # Text post-processing & spoken punctuation
│       ├── config.py         # Settings & configuration loader
│       ├── feedback.py       # Audio & TTS status announcements
│       ├── injector.py       # Cross-app clipboard & typing injection
│       ├── overlay.py        # Floating status pill & live waveform UI
│       └── transcriber.py    # faster-whisper inference wrapper
├── tests/
│   ├── test_cleaner.py       # Unit tests for text normalization
│   ├── test_config.py        # Unit tests for settings management
│   └── test_overlay.py       # Unit tests for floating pill overlay state
├── .gitignore
├── CHANGELOG.md              # Version release history
├── CODE_OF_CONDUCT.md        # Contributor Covenant v2.1
├── CONTRIBUTING.md           # How to setup dev environment & contribute
├── LICENSE                   # MIT License
├── pyproject.toml            # Modern PEP 517/621 packaging metadata
├── README.md                 # Project front page
├── requirements.txt          # Production dependencies
├── requirements-dev.txt      # Development & testing dependencies
├── run.py                    # Root entrypoint
└── start_dhwanilekh.bat      # Quick-launch script for Windows
```

---

## 🗺️ Roadmap

Check out our [Project Roadmap](docs/ROADMAP.md) to see what is planned next! Key upcoming highlights:

- [x] **Floating Status Pill Overlay**: Visual pill with live audio waveform indicating idle/listening/transcribing states.
- [ ] **Desktop System Tray Icon**: Notification area tray icon with quick settings menu.
- [ ] **Cross-Platform Support**: Linux (Wayland/X11) and macOS compatibility.
- [ ] **Local LLM Rewriting**: Optional integration with local models (via Ollama or llama.cpp) for smart punctuation, concise summaries, and email drafts.
- [ ] **Custom Vocabulary**: User-defined dictionary for domain-specific acronyms and phrases.

---

## 🤝 Contributing

Contributions are what make the open-source community such an amazing place to learn, inspire, and create. Any contributions you make are **greatly appreciated**!

Please read our [Contributing Guide](CONTRIBUTING.md) to get started with local development, running tests, and submitting pull requests.

---

## 📜 License

Distributed under the **MIT License**. See [`LICENSE`](LICENSE) for more details.

---

<div align="center">
Built with ❤️ for privacy, accessibility, and open-source freedom.
</div>
