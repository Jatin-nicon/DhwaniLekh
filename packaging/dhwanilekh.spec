# -*- mode: python ; coding: utf-8 -*-
"""
PyInstaller build specification for DhwaniLekh standalone Windows application.
Run from repo root:
    pyinstaller packaging/dhwanilekh.spec --noconfirm
"""

from pathlib import Path
from PyInstaller.utils.hooks import collect_all

ROOT_DIR = Path(SPECPATH).resolve().parent
ICON_PATH = ROOT_DIR / "assets" / "dhwanilekh.ico"

datas = []
binaries = []
hiddenimports = [
    "pyttsx3.drivers",
    "pyttsx3.drivers.sapi5",
    "comtypes",
    "comtypes.stream",
    "win32com",
    "win32com.client",
    "keyboard",
    "pyautogui",
    "pyperclip",
    "tkinter",
    "tkinter.ttk",
]

for pkg in [
    "av",
    "faster_whisper",
    "ctranslate2",
    "onnxruntime",
    "_sounddevice_data",
    "_soundfile_data",
    "pyttsx3",
]:
    pkg_datas, pkg_bins, pkg_hidden = collect_all(pkg)
    datas += pkg_datas
    binaries += pkg_bins
    hiddenimports += pkg_hidden

a = Analysis(
    [str(ROOT_DIR / "run.py")],
    pathex=[str(ROOT_DIR / "src")],
    binaries=binaries,
    datas=datas,
    hiddenimports=hiddenimports,
    hookspath=[],
    hooksconfig={},
    runtime_hooks=[],
    excludes=["pytest", "flake8", "black", "IPython", "matplotlib"],
    noarchive=False,
    optimize=0,
)

pyz = PYZ(a.pure)

exe = EXE(
    pyz,
    a.scripts,
    [],
    exclude_binaries=True,
    name="DhwaniLekh",
    debug=False,
    bootloader_ignore_signals=False,
    strip=False,
    upx=True,
    console=False,
    disable_windowed_traceback=False,
    argv_emulation=False,
    target_arch=None,
    codesign_identity=None,
    entitlements_file=None,
    icon=str(ICON_PATH) if ICON_PATH.exists() else None,
)

coll = COLLECT(
    exe,
    a.binaries,
    a.datas,
    strip=False,
    upx=True,
    upx_exclude=[],
    name="DhwaniLekh",
)
