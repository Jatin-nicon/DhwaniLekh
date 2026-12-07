"""
Audio and spoken feedback engine for DhwaniLekh.
"""

import queue
import threading
from typing import Optional


class FeedbackService:
    """Provides non-blocking console and optional TTS status announcements."""

    def __init__(self, enabled: bool = True):
        self.enabled = enabled
        self._queue: queue.Queue[str] = queue.Queue()
        self._worker: Optional[threading.Thread] = None
        if self.enabled:
            self._worker = threading.Thread(target=self._tts_loop, daemon=True)
            self._worker.start()

    def _init_engine(self):
        try:
            import pyttsx3

            engine = pyttsx3.init()
            engine.setProperty("rate", 190)
            engine.setProperty("volume", 1.0)
            for voice in engine.getProperty("voices"):
                name = (voice.name or "").lower()
                if "hazel" in name or "zira" in name or "female" in name:
                    engine.setProperty("voice", voice.id)
                    break
            return engine
        except Exception:
            return None

    def _tts_loop(self) -> None:
        engine = self._init_engine()
        if engine is None:
            return

        while True:
            message = self._queue.get()
            # Drain older queued announcements so speech stays current
            while not self._queue.empty():
                try:
                    message = self._queue.get_nowait()
                except queue.Empty:
                    break
            try:
                engine.say(message)
                engine.runAndWait()
            except Exception:
                pass

    def announce(self, message: str) -> None:
        """Announce status message via console and optional TTS."""
        print(f"[DhwaniLekh] {message}")
        if self.enabled:
            self._queue.put(message)
