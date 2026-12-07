# DhwaniLekh Architecture & System Design

This document details the internal design, threading model, component relationships, and cross-platform architecture of **DhwaniLekh** across both the **Windows Desktop (`src/dhwanilekh/`)** and **Android (`android/`)** implementations.

---

## 1. Windows Desktop Pipeline

DhwaniLekh is architected around an event-driven, thread-safe pipeline designed for minimal latency, zero focus theft, and reliable cross-application text delivery.

```mermaid
flowchart TD
    A[Global Hotkey 'ctrl+space' or Pill Click] --> B[DhwaniLekhApp.toggle_recording]
    B --> C{Is Recording?}

    %% Start Branch
    C -- No --> D[FloatingStatusOverlay: 'listening']
    D --> E[AudioRecorder: 16 kHz Float32 Stream]
    E --> F[Live RMS Level -> Waveform Bars]
    D --> G[FeedbackService: Async TTS]

    %% Stop Branch
    C -- Yes --> H[Worker Thread: AudioRecorder.stop]
    H --> I[FloatingStatusOverlay: 'transcribing']
    I --> J[Transcriber: faster-whisper int8 + VAD]
    J --> K[TextCleaner: Spoken Punctuation & Casing]
    K --> L[TextInjector: Clipboard Ctrl+V or Typing]
    L --> M[Active Desktop Application]
    L --> N[FloatingStatusOverlay: 'done' -> 'idle']
```

---

## 2. Core Python Modules (`src/dhwanilekh/`)

| Module | Primary Class / Symbol | Responsibility |
|---|---|---|
| `__init__.py` | `get_app`, `__version__` | Package metadata and lazy app loader (keeps lightweight imports fast). |
| `__main__.py` | `main()` | Enables `python -m dhwanilekh`. |
| `config.py` | `Config`, `default_settings_path()` | Dataclass config with source vs frozen `.exe` path resolution (`%APPDATA%\DhwaniLekh\settings.json`). |
| `audio.py` | `AudioRecorder` | Non-blocking 16 kHz mono capture via `sounddevice`, thread-safe `queue.Queue`, real-time RMS calculation. |
| `transcriber.py` | `Transcriber` | Lazy-loads `faster-whisper` (`WhisperModel`) on CPU with `int8` quantization and `vad_filter=True`. |
| `cleaner.py` | `TextCleaner` | Regex spoken punctuation replacement (`comma`, `period`, `new line`), whitespace cleanup, and sentence capitalization. |
| `injector.py` | `TextInjector` | Copies text via `pyperclip` and pastes via `pyautogui.hotkey("ctrl", "v")` (or types character-by-character). |
| `feedback.py` | `FeedbackService` | Non-blocking console logging + dedicated single-thread `pyttsx3` TTS queue (COM-safe on Windows). |
| `overlay.py` | `FloatingStatusOverlay` | Always-on-top, non-focus-stealing (`WS_EX_NOACTIVATE`) Tkinter pill with 60 FPS easing animation, waveform bars, and hover `×` close button. |
| `app.py` | `DhwaniLekhApp`, `_ensure_stdio()` | Coordinates hotkey hooks, state locks, worker threads, overlay loop, and consoleless `.exe` log redirection. |

---

## 3. Threading & Concurrency Model (Windows)

1. **Main Thread (UI / Event Loop)**: Runs `FloatingStatusOverlay.run()` (`tk.mainloop()`) at ~60 FPS (`16 ms` ticks), polling a thread-safe `queue.Queue` of state transitions and reading the lock-guarded `_latest_level` RMS value. On headless systems or when `show_overlay: false`, falls back to a lightweight `time.sleep(0.2)` loop.
2. **Keyboard Hook Thread**: `keyboard.add_hotkey(...)` invokes `toggle_recording()` asynchronously. A `threading.Lock` (`_state_lock`) and `_is_processing` flag prevent race conditions from rapid double-presses.
3. **Audio Stream Thread**: `sounddevice.InputStream` invokes `_callback` in real time, pushing NumPy chunks into `audio_queue` and sending normalized RMS levels (`rms * 6.0`, clamped `[0.0, 1.0]`) to the overlay.
4. **Transcription Worker Thread**: Stopping recording spawns a daemon thread (`_stop_and_process_worker`) so model loading and Whisper inference never freeze the UI animation or hotkey thread.
5. **TTS Daemon Thread**: `FeedbackService` runs `pyttsx3` inside a single dedicated daemon thread (satisfying Windows COM STA thread affinity) and drains stale queued messages.

---

## 4. Android Companion Architecture (`android/`)

Because Android apps cannot run Windows desktop Python wheels (`tkinter`, `keyboard`, `pyautogui`, `faster-whisper`) or silently inject keystrokes into third-party apps, the Android app is built natively in **Kotlin**:

| Android File | Role |
|---|---|
| `MainActivity.kt` | Setup dashboard: permissions (`RECORD_AUDIO`, `SYSTEM_ALERT_WINDOW`, `POST_NOTIFICATIONS`), offline Whisper model downloader, floating pill toggle, and last dictation preview. |
| `FloatingPillService.kt` | Foreground `microphone` service managing `WindowManager` overlay, `AudioCapture`, `WhisperEngine`, and clipboard delivery (`ClipboardManager`). |
| `FloatingPillView.kt` | Custom Android `View` with smooth `ValueAnimator` expand/collapse (`72dp×20dp` → `228dp×40dp`), 7 live waveform bars, drag, and long-press `×` close button. |
| `AudioCapture.kt` | Records 16 kHz mono PCM via `AudioRecord`, computes RMS levels, and outputs normalized `FloatArray` samples. |
| `WhisperEngine.kt` | Runs offline Whisper ONNX models via `sherpa-onnx` (`v2.0.3` prebuilt AAR with `arm64-v8a`, `armeabi-v7a`, `x86_64`). |
| `ModelManager.kt` | Downloads and extracts `.tar.bz2` Whisper ONNX models (`tiny.en`, `tiny`, `base.en`) into `filesDir/models/`. |
| `TextCleaner.kt` | Direct Kotlin port of `cleaner.py` with identical spoken punctuation and capitalization rules. |

---

## 5. Frozen Executable & Packaging Design

- **Windows Standalone (`packaging/dhwanilekh.spec`)**: PyInstaller `--onedir` windowed bundle (`console=False`) collecting `faster_whisper` (`silero_vad_v6.onnx`), `ctranslate2`, `onnxruntime`, `_sounddevice_data`, `_soundfile_data`, and `pyttsx3`.
- **Settings Resolution**: Frozen `.exe` checks for a portable `settings.json` next to `DhwaniLekh.exe`; otherwise uses `%APPDATA%\DhwaniLekh\settings.json` and writes logs to `%APPDATA%\DhwaniLekh\dhwanilekh.log`.
- **Installer (`packaging/installer.iss`)**: Inno Setup 6 script producing `DhwaniLekh-Setup-<version>-windows-x64.exe` with Start Menu, Desktop, and optional Windows Startup tasks.
