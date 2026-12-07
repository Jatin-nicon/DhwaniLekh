"""
Configuration management for DhwaniLekh.
"""

from dataclasses import asdict, dataclass
import json
import os
from pathlib import Path
import sys
from typing import Any, Dict, Optional


def is_frozen() -> bool:
    """Return True when running from a packaged executable (e.g. PyInstaller)."""
    return bool(getattr(sys, "frozen", False))


def get_app_data_dir() -> Path:
    """Return the per-user application data directory for DhwaniLekh."""
    if sys.platform == "win32":
        base = Path(os.environ.get("APPDATA", str(Path.home() / "AppData" / "Roaming")))
        return base / "DhwaniLekh"
    if sys.platform == "darwin":
        return Path.home() / "Library" / "Application Support" / "DhwaniLekh"
    xdg_config = Path(os.environ.get("XDG_CONFIG_HOME", str(Path.home() / ".config")))
    return xdg_config / "dhwanilekh"


def default_settings_path() -> Path:
    """Resolve the default settings.json location for source or packaged runs."""
    if is_frozen():
        portable_path = Path(sys.executable).resolve().parent / "settings.json"
        if portable_path.exists():
            return portable_path
        return get_app_data_dir() / "settings.json"
    return Path("settings.json")


def default_log_path() -> Path:
    """Return the default log file path used when running without a console window."""
    return get_app_data_dir() / "dhwanilekh.log"


@dataclass
class Config:
    hotkey: str = "ctrl+space"
    model_size: str = "base"
    compute_type: str = "int8"
    sample_rate: int = 16000
    language: Optional[str] = "en"
    paste_mode: str = "clipboard"  # "clipboard" or "typing"
    speak_status: bool = True
    show_overlay: bool = True
    overlay_position: str = "bottom"  # "bottom" or "top"

    @classmethod
    def from_dict(cls, data: Dict[str, Any]) -> "Config":
        valid_fields = {k: v for k, v in data.items() if k in cls.__dataclass_fields__}
        return cls(**valid_fields)

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)

    @classmethod
    def load(cls, path: Optional[Path] = None) -> "Config":
        if path is None:
            path = default_settings_path()
        if path.exists():
            try:
                data = json.loads(path.read_text(encoding="utf-8"))
                return cls.from_dict(data)
            except Exception:
                return cls()
        config = cls()
        config.save(path)
        return config

    def save(self, path: Optional[Path] = None) -> None:
        if path is None:
            path = default_settings_path()
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(self.to_dict(), indent=2), encoding="utf-8")
