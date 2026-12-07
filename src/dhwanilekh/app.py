"""
Main application coordinator for DhwaniLekh.
"""

from pathlib import Path
import threading
import time
from typing import Optional

import keyboard

from dhwanilekh.audio import AudioRecorder
from dhwanilekh.cleaner import TextCleaner
from dhwanilekh.config import Config
from dhwanilekh.feedback import FeedbackService
from dhwanilekh.injector import TextInjector
from dhwanilekh.overlay import FloatingStatusOverlay
from dhwanilekh.transcriber import Transcriber


class DhwaniLekhApp:
    """Coordinates hotkey listeners, floating overlay, recording, transcription, and typing."""

    def __init__(self, config_path: Optional[Path] = None):
        self.config = Config.load(config_path)
        self.feedback = FeedbackService(enabled=self.config.speak_status)
        self.overlay: Optional[FloatingStatusOverlay] = (
            FloatingStatusOverlay(
                hotkey=self.config.hotkey,
                position=self.config.overlay_position,
                on_toggle=self.toggle_recording,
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
        audio_file = self.audio.stop()

        if not audio_file:
            self.feedback.announce("No audio captured.")
            if self.overlay is not None:
                self.overlay.set_state("warning", "No audio captured")
            return

        try:
            raw_text = self.transcriber.transcribe(audio_file)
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
    """CLI entrypoint."""
    app = DhwaniLekhApp()
    app.run()


if __name__ == "__main__":
    main()
