"""
Unit tests for Transcriber and AudioRecorder array handling.
"""

from pathlib import Path
from types import SimpleNamespace
import unittest

import numpy as np

from dhwanilekh.audio import AudioRecorder
from dhwanilekh.transcriber import Transcriber


class _FakeWhisperModel:
    def __init__(self):
        self.last_source = None

    def transcribe(self, source, language=None, vad_filter=True, beam_size=1):
        self.last_source = source
        return [SimpleNamespace(text="hello world")], None


class TestTranscriber(unittest.TestCase):
    def test_transcribe_accepts_numpy_array_without_file_decode(self):
        transcriber = Transcriber(language="en")
        fake_model = _FakeWhisperModel()
        transcriber._model = fake_model

        samples = np.zeros(16000, dtype=np.float32)
        result = transcriber.transcribe(samples)

        self.assertEqual(result, "hello world")
        self.assertIs(fake_model.last_source, samples)

    def test_transcribe_converts_path_to_str(self):
        transcriber = Transcriber(language="en")
        fake_model = _FakeWhisperModel()
        transcriber._model = fake_model

        path = Path("sample.wav")
        result = transcriber.transcribe(path)

        self.assertEqual(result, "hello world")
        self.assertEqual(fake_model.last_source, "sample.wav")

    def test_audio_recorder_stop_audio_returns_1d_float32(self):
        recorder = AudioRecorder(sample_rate=16000)
        recorder.is_recording = True
        recorder.audio_frames = [
            np.ones((400, 1), dtype=np.float32) * 0.25,
            np.ones((600, 1), dtype=np.float32) * -0.25,
        ]
        samples = recorder.stop_audio()

        self.assertIsNotNone(samples)
        self.assertEqual(samples.ndim, 1)
        self.assertEqual(samples.dtype, np.float32)
        self.assertEqual(samples.shape[0], 1000)


if __name__ == "__main__":
    unittest.main()
