"""
Speech transcription engine for DhwaniLekh using faster-whisper.
"""

from pathlib import Path
from typing import Callable, Optional, Union

from faster_whisper import WhisperModel
import numpy as np


class Transcriber:
    """Manages speech-to-text inference with faster-whisper."""

    def __init__(
        self,
        model_size: str = "base",
        compute_type: str = "int8",
        device: str = "cpu",
        language: Optional[str] = "en",
        on_status: Optional[Callable[[str], None]] = None,
    ):
        self.model_size = model_size
        self.compute_type = compute_type
        self.device = device
        self.language = language
        self.on_status = on_status or (lambda msg: None)
        self._model: Optional[WhisperModel] = None

    def ensure_model(self) -> WhisperModel:
        """Lazily load the Whisper model upon first transcription request."""
        if self._model is None:
            self.on_status("Loading transcription model...")
            self._model = WhisperModel(
                self.model_size,
                device=self.device,
                compute_type=self.compute_type,
            )
            self.on_status("Model loaded.")
        return self._model

    def transcribe(self, audio: Union[Path, str, np.ndarray]) -> str:
        """Transcribe a 16 kHz float32 numpy array or audio file path and return text."""
        model = self.ensure_model()
        source = str(audio) if isinstance(audio, Path) else audio
        segments, _ = model.transcribe(
            source,
            language=self.language,
            vad_filter=True,
            beam_size=1,
        )
        return " ".join(segment.text.strip() for segment in segments).strip()
