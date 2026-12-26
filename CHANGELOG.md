# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

---

## [1.0.0] - 2026-12-26

### Changed
- Promoted the local-first Windows desktop (`.exe` / installer) and Android (`.apk`) voice-to-text dictation release (`v0.3.1`) as the DhwaniLekh `1.0.0` baseline release.

---

## [0.3.1] - 2026-12-07

### Fixed
- Fixed `"open() got an unexpected keyword argument 'metadata_errors'"` transcription failure in the standalone Windows `DhwaniLekh.exe` by passing recorded 16 kHz `float32` NumPy audio arrays directly to `faster-whisper` (eliminating temp WAV decoding via `av.open`) and explicitly collecting `av` in `packaging/dhwanilekh.spec`.
- Added traceback logging in `dhwanilekh.log` on transcription errors.

---

## [0.3.0] - 2026-12-07

### Added
- Android **Auto-Show on Text Focus**: Added `DhwaniLekhAccessibilityService` so the floating pill automatically appears only when an editable text field is focused (or the keyboard is active) and hides when idle outside text fields.
- Android **Direct Paste into Active App**: Transcribed text is now pasted directly into the focused text field (`ACTION_PASTE` with cursor-splice `ACTION_SET_TEXT` fallback), matching the Windows experience while keeping clipboard fallback if needed.
- Added **Auto-Show & Direct Paste (Accessibility)** setup row in `MainActivity` and unit tests (`TextSpliceTest`).

---

## [0.2.1] - 2026-12-07

### Added
- Android 13+ **Restricted Settings** helper card and **Open App Info** shortcut inside `MainActivity` so users installing the `.apk` can unlock *Display over other apps* without hunting through system settings.

---

## [0.2.0] - 2026-12-07

### Added
- Native **Android APK** companion app (`android/`, Kotlin) with 100% offline `sherpa-onnx` Whisper transcription (`tiny.en`, `tiny`, `base.en`), 16 kHz `AudioRecord` capture, floating status pill overlay, auto-clipboard copy, and `TextCleaner` parity.
- Complete **GitHub Pages documentation site** (`docs/index.html`, `docs/view.html`, `docs/GUIDE.md`, `docs/styles.css`, `docs/comparison.html`) with in-browser Markdown rendering and interactive pill state preview.
- Unified GitHub Actions release pipeline (`.github/workflows/release.yml`) publishing Windows Installer (`.exe`), Windows Portable `.zip`, and Android `.apk` together on `v*` tags.

---

## [0.1.0] - 2026-12-07

### Added
- Initial MVP release of **DhwaniLekh** (`0.1.0`).
- Standard open-source project structure (`src/dhwanilekh/`), automated tests, CI workflow, and community docs (`CONTRIBUTING.md`, `CODE_OF_CONDUCT.md`, `SECURITY.md`).
- Global hotkey toggle (default `Ctrl+Space`) to start and stop audio capture.
- Local offline speech-to-text transcription using `faster-whisper` (`int8` quantized CPU inference with VAD).
- Non-blocking microphone capture via `sounddevice` with real-time RMS audio level tracking.
- Wispr Flow-style floating status pill overlay (`FloatingStatusOverlay`) with:
  - Compact resting pill that smoothly expands on hover or active dictation.
  - Real-time audio-reactive waveform bars while listening.
  - Visible `×` close button on hover and right-click quick menu (`Start / Stop Listening`, `Reset Position`, `Open Settings Folder`, `Quit DhwaniLekh`).
- Spoken punctuation commands (e.g., "comma", "period", "question mark", "new line", "new paragraph") and smart capitalization.
- Automatic clipboard paste (`Ctrl+V`) and keystroke typing injection into active desktop applications.
- Non-blocking text-to-speech status feedback via `pyttsx3`.
- Standalone Windows desktop packaging (`DhwaniLekh.exe`, portable ZIP, and Inno Setup installer) with automated GitHub Releases workflow.
