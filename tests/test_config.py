"""
Unit tests for Config management.
"""

from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

from dhwanilekh.config import Config, default_settings_path, get_app_data_dir


class TestConfig(unittest.TestCase):
    def test_default_values(self):
        cfg = Config()
        self.assertEqual(cfg.hotkey, "ctrl+space")
        self.assertEqual(cfg.model_size, "base")
        self.assertEqual(cfg.compute_type, "int8")
        self.assertEqual(cfg.sample_rate, 16000)
        self.assertEqual(cfg.language, "en")
        self.assertEqual(cfg.paste_mode, "clipboard")
        self.assertTrue(cfg.speak_status)
        self.assertTrue(cfg.show_overlay)
        self.assertEqual(cfg.overlay_position, "bottom")

    def test_from_dict_and_to_dict(self):
        custom = {
            "hotkey": "alt+d",
            "model_size": "small",
            "language": "hi",
            "speak_status": False,
            "show_overlay": False,
            "overlay_position": "top",
        }
        cfg = Config.from_dict(custom)
        self.assertEqual(cfg.hotkey, "alt+d")
        self.assertEqual(cfg.model_size, "small")
        self.assertEqual(cfg.language, "hi")
        self.assertFalse(cfg.speak_status)
        self.assertFalse(cfg.show_overlay)
        self.assertEqual(cfg.overlay_position, "top")
        self.assertEqual(cfg.paste_mode, "clipboard")

        data = cfg.to_dict()
        self.assertEqual(data["hotkey"], "alt+d")
        self.assertEqual(data["language"], "hi")
        self.assertFalse(data["show_overlay"])
        self.assertEqual(data["overlay_position"], "top")

    def test_save_and_load(self):
        with tempfile.TemporaryDirectory() as tmpdir:
            file_path = Path(tmpdir) / "test_settings.json"
            cfg = Config(hotkey="ctrl+shift+v", model_size="tiny", overlay_position="top")
            cfg.save(file_path)

            self.assertTrue(file_path.exists())
            loaded = Config.load(file_path)
            self.assertEqual(loaded.hotkey, "ctrl+shift+v")
            self.assertEqual(loaded.model_size, "tiny")
            self.assertEqual(loaded.overlay_position, "top")

    def test_default_settings_path_source_vs_frozen(self):
        with patch.object(sys, "frozen", False, create=True):
            self.assertEqual(default_settings_path(), Path("settings.json"))

        with tempfile.TemporaryDirectory() as tmpdir:
            resolved_tmp = Path(tmpdir).resolve()
            fake_exe = resolved_tmp / "DhwaniLekh.exe"
            fake_exe.write_text("", encoding="utf-8")
            with patch.object(sys, "frozen", True, create=True), patch.object(
                sys, "executable", str(fake_exe)
            ):
                # Without portable settings.json, uses app data directory
                self.assertEqual(
                    default_settings_path(),
                    get_app_data_dir() / "settings.json",
                )
                # With portable settings.json next to executable, prefers portable file
                portable = resolved_tmp / "settings.json"
                portable.write_text("{}", encoding="utf-8")
                self.assertEqual(default_settings_path(), portable)


if __name__ == "__main__":
    unittest.main()
