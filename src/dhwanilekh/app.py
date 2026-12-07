"""
Main application coordinator for DhwaniLekh.
"""

import os
from pathlib import Path
import subprocess
import sys
import threading
import time
import traceback
from typing import Optional

import keyboard
import numpy as np

from dhwanilekh.audio import AudioRecorder
from dhwanilekh.cleaner import TextCleaner
from dhwanilekh.config import Config, default_log_path, default_settings_path
from dhwanilekh.feedback import FeedbackService
from dhwanilekh.injector import TextInjector
from dhwanilekh.overlay import FloatingStatusOverlay
from dhwanilekh.transcriber import Transcriber


def _ensure_stdio() -> None:
    """Redirect stdout/stderr to a log file when running without a console (e.g. .exe)."""
    if sys.stdout is not None and sys.stderr is not None:
        return
    try:
        log_path = default_log_path()
        log_path.parent.mkdir(parents=True, exist_ok=True)
        log_stream = open(log_path, "a", encoding="utf-8", buffering=1)
        if sys.stdout is None:
            sys.stdout = log_stream
        if sys.stderr is None:
            sys.stderr = log_stream
    except Exception:
        devnull = open(os.devnull, "w", encoding="utf-8")
        if sys.stdout is None:
            sys.stdout = devnull
        if sys.stderr is None:
            sys.stderr = devnull


class DhwaniLekhApp:
    """Coordinates hotkey listeners, floating overlay, recording, transcription, and typing."""

    def __init__(self, config_path: Optional[Path] = None):
        self.config_path = config_path or default_settings_path()
        self.config = Config.load(self.config_path)
        self.feedback = FeedbackService(enabled=self.config.speak_status)
        self.overlay: Optional[FloatingStatusOverlay] = (
            FloatingStatusOverlay(
                hotkey=self.config.hotkey,
                position=self.config.overlay_position,
                on_toggle=self.toggle_recording,
                on_open_settings=self.open_settings_folder,
                on_quit=self.stop,
            )
            if self.config.show_overlay
            else None
        )
        self.audio = AudioRecorder(
            sample_rate=self.config.sample_rate,
            on_level=self._on_audio_level,
        )
        self.cleaner = TextCleaner()
        self.injector = TextInjector(mode=self.config.paste_mode)
        self.transcriber = Transcriber(
            model_size=self.config.model_size,
            compute_type=self.config.compute_type,
            language=self.config.language,
            on_status=self._on_transcriber_status,
        )
        self.running = False
        self._state_lock = threading.Lock()
        self._is_processing = False

    def open_settings_folder(self) -> None:
        """Open the folder containing settings.json in the OS file manager."""
        folder = self.config_path.resolve().parent
        folder.mkdir(parents=True, exist_ok=True)
        try:
            if sys.platform == "win32":
                os.startfile(str(folder))
            elif sys.platform == "darwin":
                subprocess.Popen(["open", str(folder)])
            else:
                subprocess.Popen(["xdg-open", str(folder)])
        except Exception as exc:
            print(f"[DhwaniLekh] Failed to open settings folder: {exc}")

    def _on_audio_level(self, level: float) -> None:
        if self.overlay is not None:
            self.overlay.push_audio_level(level)

    def _on_transcriber_status(self, message: str) -> None:
        self.feedback.announce(message)
        if self.overlay is not None:
            lower = message.lower()
            if "loading" in lower:
                self.overlay.set_state("loading", "Loading model...")
            elif "loaded" in lower:
                self.overlay.set_state("transcribing", "Transcribing...")

    def toggle_recording(self) -> None:
        """Toggle audio recording on and off."""
        with self._state_lock:
            if self._is_processing:
                return
            if self.audio.is_recording:
                self._is_processing = True
                should_stop = True
            else:
                should_stop = False

        if should_stop:
            if self.overlay is not None:
                self.overlay.set_state("transcribing", "Transcribing...")
            threading.Thread(target=self._stop_and_process_worker, daemon=True).start()
        else:
            self.start_recording()

    def start_recording(self) -> None:
        """Begin audio capture."""
        if self.overlay is not None:
            self.overlay.set_state("listening")
        self.audio.start()
        self.feedback.announce("Recording started.")

    def _stop_and_process_worker(self) -> None:
        try:
            self.stop_and_process()
        finally:
            with self._state_lock:
                self._is_processing = False

    def stop_and_process(self) -> None:
        """Stop capture, transcribe speech, format, and inject text."""
        self.feedback.announce("Transcribing...")
        samples = self.audio.stop_audio()

        if samples is None or samples.size == 0:
            self.feedback.announce("No audio captured.")
            if self.overlay is not None:
                self.overlay.set_state("warning", "No audio captured")
            return

        # Resample in-memory if user configured a sample rate other than 16 kHz
        if self.config.sample_rate != 16000 and samples.size > 1:
            target_len = max(1, int(round(samples.size * 16000 / self.config.sample_rate)))
            old_idx = np.linspace(0.0, 1.0, num=samples.size, dtype=np.float64)
            new_idx = np.linspace(0.0, 1.0, num=target_len, dtype=np.float64)
            samples = np.interp(new_idx, old_idx, samples).astype(np.float32)

        try:
            raw_text = self.transcriber.transcribe(samples)
            if not raw_text:
                self.feedback.announce("No speech detected.")
                if self.overlay is not None:
                    self.overlay.set_state("warning", "No speech detected")
                return

            clean_text = self.cleaner.clean(raw_text)
            self.injector.inject(clean_text)
            self.feedback.announce("Done.")
            if self.overlay is not None:
                self.overlay.set_state("done", "Pasted!")
        except Exception as e:
            traceback.print_exc()
            self.feedback.announce(f"Error during transcription: {e}")
            if self.overlay is not None:
                self.overlay.set_state("error", "Transcription error")

    def stop(self) -> None:
        """Shut down hotkeys and status overlay cleanly."""
        self.running = False
        try:
            keyboard.unhook_all_hotkeys()
        except Exception:
            pass
        if self.overlay is not None:
            self.overlay.stop()

    def run(self) -> None:
        """Start listening for global hotkey and run the event loop."""
        self.running = True
        print("=" * 60)
        print("  DhwaniLekh (ध्वनिलेख) — Local Voice-to-Text Dictation")
        print("=" * 60)
        print(f"  • Global Hotkey : {self.config.hotkey}")
        print(f"  • Model Size    : {self.config.model_size}")
        print(f"  • Language      : {self.config.language or 'auto-detect'}")
        print(f"  • Paste Mode    : {self.config.paste_mode}")
        print(f"  • Status Pill   : {'enabled (' + self.config.overlay_position + ')' if self.config.show_overlay else 'disabled'}")
        print(f"  • Settings Path : {self.config_path}")
        print("=" * 60)
        print("Press the hotkey (or click the floating pill) to start/stop recording.")
        print("Press Ctrl+C in this terminal (or right-click pill -> Quit) to exit.\n")

        self.feedback.announce("DhwaniLekh is ready.")
        keyboard.add_hotkey(self.config.hotkey, self.toggle_recording, suppress=False)

        try:
            overlay_active = self.overlay.run() if self.overlay is not None else False
            if not overlay_active:
                while self.running:
                    time.sleep(0.2)
        except KeyboardInterrupt:
            self.feedback.announce("Stopping DhwaniLekh.")
        finally:
            self.stop()


def main() -> None:
    """CLI / Desktop app entrypoint."""
    _ensure_stdio()
    app = DhwaniLekhApp()
    app.run()


if __name__ == "__main__":
    main()
