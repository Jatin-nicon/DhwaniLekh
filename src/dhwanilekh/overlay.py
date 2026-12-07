"""
Floating status pill overlay for DhwaniLekh (Wispr Flow style).

Displays a compact, unobtrusive capsule at rest that smoothly animates open
on hover or during active dictation (listening with live waveform, transcribing, done).
"""

from collections import deque
from dataclasses import dataclass
import math
import queue
import sys
import threading
import time
from typing import Callable, Deque, Optional, Tuple


@dataclass(frozen=True)
class OverlayStateEvent:
    state: str
    message: str = ""


class FloatingStatusOverlay:
    """Thread-safe floating pill UI showing live dictation status."""

    TRANSPARENT_KEY = "#010203"
    NUM_BARS = 7
    FRAME_MS = 16  # ~60 FPS animation
    ANIM_DURATION_SEC = 0.24

    # Compact resting size (logical pixels before DPI scaling)
    COMPACT_WIDTH = 68
    COMPACT_HEIGHT = 18

    # Expanded size on hover or active states (logical pixels before DPI scaling)
    EXPANDED_WIDTH = 232
    EXPANDED_HEIGHT = 38

    # Visual styling per state: (bg_color, border_color, accent_color, text_color)
    STATE_STYLES = {
        "idle": ("#141824", "#3f3f46", "#64748b", "#cbd5e1"),
        "listening": ("#111827", "#ef4444", "#ef4444", "#ffffff"),
        "loading": ("#111827", "#3b82f6", "#60a5fa", "#e2e8f0"),
        "transcribing": ("#111827", "#3b82f6", "#38bdf8", "#ffffff"),
        "done": ("#0f1f18", "#22c55e", "#4ade80", "#dcfce7"),
        "warning": ("#1f1a10", "#f59e0b", "#fbbf24", "#fef3c7"),
        "error": ("#241114", "#ef4444", "#f87171", "#fee2e2"),
    }

    def __init__(
        self,
        hotkey: str = "ctrl+space",
        position: str = "bottom",
        on_toggle: Optional[Callable[[], None]] = None,
        on_open_settings: Optional[Callable[[], None]] = None,
        on_quit: Optional[Callable[[], None]] = None,
    ):
        self.hotkey = hotkey
        self.position = position if position in ("bottom", "top") else "bottom"
        self.on_toggle = on_toggle
        self.on_open_settings = on_open_settings
        self.on_quit = on_quit

        self._event_queue: queue.Queue[OverlayStateEvent] = queue.Queue()
        self._level_lock = threading.Lock()
        self._latest_level: float = 0.0
        self._bar_levels: Deque[float] = deque([0.12] * self.NUM_BARS, maxlen=self.NUM_BARS)

        self._state: str = "idle"
        self._message: str = ""
        self._auto_reset_at: Optional[float] = None
        self._tick: int = 0
        self._stop_requested: bool = False
        self._hovered: bool = False
        self._close_hovered: bool = False
        self._leave_job = None

        # Smooth animation state: 0.0 = compact, 1.0 = expanded
        self._anim_progress: float = 0.0
        self._last_frame_time: float = time.monotonic()

        self._root = None
        self._canvas = None
        self._menu = None
        self._drag_origin: Optional[Tuple[int, int, int, int]] = None
        self._dragged: bool = False

        self._supports_colorkey: bool = sys.platform == "win32"
        self._scale: float = 1.0
        self._current_w: int = self.COMPACT_WIDTH
        self._current_h: int = self.COMPACT_HEIGHT
        self._win_w: int = self.COMPACT_WIDTH
        self._win_h: int = self.COMPACT_HEIGHT
        self._center_x: int = 0
        self._anchor_y: int = 0

    def _s(self, value: float) -> int:
        """Scale a logical pixel value according to display DPI."""
        return max(1, int(round(value * self._scale)))

    def is_expanded(self) -> bool:
        """Return True when the pill targets its expanded size."""
        return self._hovered or self._state != "idle"

    @staticmethod
    def _ease_in_out(t: float) -> float:
        """Smoothstep easing curve for fluid acceleration and deceleration."""
        clamped = min(1.0, max(0.0, t))
        return clamped * clamped * (3.0 - 2.0 * clamped)

    def _current_dimensions(self) -> Tuple[int, int]:
        """Compute current interpolated pill dimensions based on animation progress."""
        eased = self._ease_in_out(self._anim_progress)
        cw, ch = self._s(self.COMPACT_WIDTH), self._s(self.COMPACT_HEIGHT)
        ew, eh = self._s(self.EXPANDED_WIDTH), self._s(self.EXPANDED_HEIGHT)
        w = int(round(cw + (ew - cw) * eased))
        h = int(round(ch + (eh - ch) * eased))
        return w, h

    def _target_dimensions(self) -> Tuple[int, int]:
        if self.is_expanded():
            return self._s(self.EXPANDED_WIDTH), self._s(self.EXPANDED_HEIGHT)
        return self._s(self.COMPACT_WIDTH), self._s(self.COMPACT_HEIGHT)

    # ------------------------------------------------------------------
    # Thread-safe external API (safe to call from any thread)
    # ------------------------------------------------------------------

    def set_state(self, state: str, message: str = "") -> None:
        """Schedule a UI state transition."""
        self._event_queue.put(OverlayStateEvent(state=state, message=message))

    def push_audio_level(self, level: float) -> None:
        """Update the latest normalized microphone RMS level [0.0, 1.0]."""
        clamped = min(1.0, max(0.0, float(level)))
        with self._level_lock:
            self._latest_level = clamped

    def stop(self) -> None:
        """Request the overlay event loop to shut down."""
        self._stop_requested = True

    # ------------------------------------------------------------------
    # Tkinter lifecycle (runs on main thread)
    # ------------------------------------------------------------------

    def run(self) -> bool:
        """Initialize and run the floating pill UI loop. Returns False if display unavailable."""
        try:
            import tkinter as tk
        except Exception as exc:
            print(f"[DhwaniLekh] Tkinter unavailable; running without overlay ({exc}).")
            return False

        self._enable_dpi_awareness()

        try:
            root = tk.Tk()
        except Exception as exc:
            print(f"[DhwaniLekh] Display unavailable; running without overlay ({exc}).")
            return False

        self._root = root
        try:
            dpi = float(root.winfo_fpixels("1i"))
            self._scale = max(1.0, dpi / 96.0)
        except Exception:
            self._scale = 1.0

        self._anim_progress = 1.0 if self.is_expanded() else 0.0
        self._current_w, self._current_h = self._current_dimensions()

        if self._supports_colorkey:
            # Keep window at expanded dimensions on Windows so capsule animates inside
            # the transparent canvas at 60fps with zero window-resize flicker.
            self._win_w = self._s(self.EXPANDED_WIDTH)
            self._win_h = self._s(self.EXPANDED_HEIGHT)
        else:
            self._win_w = self._current_w
            self._win_h = self._current_h

        root.title("DhwaniLekh Status")
        root.overrideredirect(True)
        root.attributes("-topmost", True)
        root.configure(bg=self.TRANSPARENT_KEY)

        if self._supports_colorkey:
            try:
                root.attributes("-transparentcolor", self.TRANSPARENT_KEY)
            except Exception:
                self._supports_colorkey = False
                self._win_w = self._current_w
                self._win_h = self._current_h

        canvas = tk.Canvas(
            root,
            width=self._win_w,
            height=self._win_h,
            bg=self.TRANSPARENT_KEY,
            highlightthickness=0,
            bd=0,
            cursor="hand2",
        )
        canvas.pack(fill="both", expand=True)
        self._canvas = canvas

        self._place_default_position()
        root.update_idletasks()
        self._apply_no_activate()

        canvas.bind("<Enter>", self._on_mouse_enter)
        canvas.bind("<Leave>", self._on_mouse_leave)
        canvas.bind("<Motion>", self._on_mouse_motion)
        canvas.bind("<ButtonPress-1>", self._on_mouse_down)
        canvas.bind("<B1-Motion>", self._on_mouse_drag)
        canvas.bind("<ButtonRelease-1>", self._on_mouse_up)
        canvas.bind("<Button-3>", self._on_right_click)

        self._build_context_menu(tk)
        self._last_frame_time = time.monotonic()
        self._redraw()
        root.after(self.FRAME_MS, self._poll_and_animate)

        try:
            root.mainloop()
        except KeyboardInterrupt:
            self._shutdown_tk()
        return True

    def _enable_dpi_awareness(self) -> None:
        if sys.platform == "win32":
            try:
                import ctypes
                ctypes.windll.shcore.SetProcessDpiAwareness(1)
            except Exception:
                pass

    def _apply_no_activate(self) -> None:
        if sys.platform != "win32" or self._root is None:
            return
        try:
            import ctypes
            hwnd = ctypes.windll.user32.GetParent(self._root.winfo_id())
            if not hwnd:
                hwnd = self._root.winfo_id()
            GWL_EXSTYLE = -20
            WS_EX_NOACTIVATE = 0x08000000
            WS_EX_TOOLWINDOW = 0x00000080
            style = ctypes.windll.user32.GetWindowLongW(hwnd, GWL_EXSTYLE)
            ctypes.windll.user32.SetWindowLongW(
                hwnd, GWL_EXSTYLE, style | WS_EX_NOACTIVATE | WS_EX_TOOLWINDOW
            )
        except Exception:
            pass

    def _place_default_position(self) -> None:
        if self._root is None:
            return
        screen_w = self._root.winfo_screenwidth()
        screen_h = self._root.winfo_screenheight()
        self._center_x = screen_w // 2
        margin = self._s(16)
        if self.position == "top":
            self._anchor_y = margin
        else:
            self._anchor_y = max(margin + self._win_h, screen_h - self._s(56))
        self._apply_geometry()

    def _apply_geometry(self) -> None:
        if self._root is None:
            return
        screen_w = self._root.winfo_screenwidth()
        screen_h = self._root.winfo_screenheight()
        pad = self._s(8)

        x = max(pad, min(screen_w - self._win_w - pad, self._center_x - self._win_w // 2))
        if self.position == "top":
            y = max(pad, min(screen_h - self._win_h - pad, self._anchor_y))
        else:
            y = max(pad, min(screen_h - self._win_h - pad, self._anchor_y - self._win_h))

        if self._canvas is not None:
            self._canvas.config(width=self._win_w, height=self._win_h)
        self._root.geometry(f"{self._win_w}x{self._win_h}+{x}+{y}")

    def _capsule_bounds_in_canvas(self) -> Tuple[int, int, int, int]:
        """Return (x0, y0, x1, y1) of the animated capsule inside the canvas."""
        x0 = (self._win_w - self._current_w) // 2
        if self.position == "top":
            y0 = 0
        else:
            y0 = self._win_h - self._current_h
        return x0, y0, x0 + self._current_w, y0 + self._current_h

    def _close_button_center(self) -> Tuple[int, int, int]:
        """Return (cx, cy, hit_radius) of the close button inside the canvas."""
        x0, y0, _x1, _y1 = self._capsule_bounds_in_canvas()
        cx = x0 + self._current_w - self._s(19)
        cy = y0 + self._current_h // 2
        return cx, cy, self._s(11)

    def _is_close_button_visible(self) -> bool:
        """Close button is shown on the expanded idle pill."""
        return self._state == "idle" and self._ease_in_out(self._anim_progress) >= 0.72

    def _is_point_in_close_button(self, x: int, y: int) -> bool:
        if not self._is_close_button_visible():
            return False
        cx, cy, r = self._close_button_center()
        return (x - cx) ** 2 + (y - cy) ** 2 <= r * r

    def _build_context_menu(self, tk_mod) -> None:
        menu = tk_mod.Menu(
            self._root,
            tearoff=0,
            bg="#1e293b",
            fg="#f8fafc",
            activebackground="#334155",
            activeforeground="#ffffff",
        )
        menu.add_command(label="Start / Stop Listening", command=self._trigger_toggle)
        menu.add_command(label="Reset Position", command=self._place_default_position)
        if self.on_open_settings is not None:
            menu.add_command(label="Open Settings Folder", command=self._trigger_open_settings)
        menu.add_separator()
        menu.add_command(label="Quit DhwaniLekh", command=self._trigger_quit)
        self._menu = menu

    def _on_mouse_enter(self, _event) -> None:
        if self._root is not None and self._leave_job is not None:
            try:
                self._root.after_cancel(self._leave_job)
            except Exception:
                pass
            self._leave_job = None
        self._hovered = True

    def _on_mouse_leave(self, _event) -> None:
        if self._root is None:
            return
        if self._leave_job is not None:
            try:
                self._root.after_cancel(self._leave_job)
            except Exception:
                pass
        self._leave_job = self._root.after(140, self._check_hover_leave)

    def _check_hover_leave(self) -> None:
        self._leave_job = None
        if self._root is None or self._drag_origin is not None:
            return
        try:
            px, py = self._root.winfo_pointerxy()
            rx = self._root.winfo_rootx()
            ry = self._root.winfo_rooty()
            x0, y0, x1, y1 = self._capsule_bounds_in_canvas()
            inside = (rx + x0 <= px <= rx + x1) and (ry + y0 <= py <= ry + y1)
        except Exception:
            inside = False

        if not inside:
            self._hovered = False
            self._close_hovered = False

    def _on_mouse_motion(self, event) -> None:
        self._close_hovered = self._is_point_in_close_button(event.x, event.y)

    def _on_mouse_down(self, event) -> None:
        if self._root is None:
            return
        self._drag_origin = (
            event.x_root,
            event.y_root,
            self._root.winfo_x(),
            self._root.winfo_y(),
        )
        self._dragged = False

    def _on_mouse_drag(self, event) -> None:
        if self._root is None or self._drag_origin is None:
            return
        start_x, start_y, win_x, win_y = self._drag_origin
        dx = event.x_root - start_x
        dy = event.y_root - start_y
        if abs(dx) > 4 or abs(dy) > 4:
            self._dragged = True
        if self._dragged:
            new_x = win_x + dx
            new_y = win_y + dy
            self._center_x = new_x + self._win_w // 2
            self._anchor_y = new_y if self.position == "top" else (new_y + self._win_h)
            self._root.geometry(f"{self._win_w}x{self._win_h}+{new_x}+{new_y}")

    def _on_mouse_up(self, event) -> None:
        was_dragged = self._dragged
        self._drag_origin = None
        self._dragged = False
        if not was_dragged:
            if self._is_point_in_close_button(event.x, event.y):
                self._trigger_quit()
            else:
                self._trigger_toggle()

    def _on_right_click(self, event) -> None:
        if self._menu is not None:
            try:
                self._menu.tk_popup(event.x_root, event.y_root)
            finally:
                self._menu.grab_release()

    def _trigger_toggle(self) -> None:
        if self.on_toggle is not None:
            self.on_toggle()

    def _trigger_open_settings(self) -> None:
        if self.on_open_settings is not None:
            self.on_open_settings()

    def _trigger_quit(self) -> None:
        if self.on_quit is not None:
            self.on_quit()
        self._stop_requested = True

    def _shutdown_tk(self) -> None:
        if self._root is not None:
            try:
                self._root.quit()
                self._root.destroy()
            except Exception:
                pass
            self._root = None

    # ------------------------------------------------------------------
    # Event polling & rendering
    # ------------------------------------------------------------------

    def _advance_animation(self, dt: float) -> None:
        target = 1.0 if self.is_expanded() else 0.0
        if self._anim_progress != target:
            step = max(0.01, dt / self.ANIM_DURATION_SEC)
            if self._anim_progress < target:
                self._anim_progress = min(target, self._anim_progress + step)
            else:
                self._anim_progress = max(target, self._anim_progress - step)

        new_w, new_h = self._current_dimensions()
        if new_w != self._current_w or new_h != self._current_h:
            self._current_w = new_w
            self._current_h = new_h
            if not self._supports_colorkey:
                self._win_w = new_w
                self._win_h = new_h
                self._apply_geometry()

    def _poll_and_animate(self) -> None:
        if self._root is None:
            return
        if self._stop_requested:
            self._shutdown_tk()
            return

        now = time.monotonic()
        dt = min(0.05, max(0.001, now - self._last_frame_time))
        self._last_frame_time = now

        # Drain pending state events
        while True:
            try:
                evt = self._event_queue.get_nowait()
            except queue.Empty:
                break

            self._state = evt.state if evt.state in self.STATE_STYLES else "idle"
            self._message = evt.message

            if self._state == "done":
                self._auto_reset_at = now + 1.3
            elif self._state in ("warning", "error"):
                self._auto_reset_at = now + 1.8
            else:
                self._auto_reset_at = None

        # Revert temporary confirmation/error states back to idle
        if self._auto_reset_at is not None and now >= self._auto_reset_at:
            self._state = "idle"
            self._message = ""
            self._auto_reset_at = None

        self._advance_animation(dt)

        # Update audio waveform history when listening (~30Hz visual shift)
        if self._state == "listening" and (self._tick % 2 == 0):
            with self._level_lock:
                lvl = self._latest_level
            ambient = 0.14 + 0.08 * math.sin(self._tick * 0.18)
            bar_val = min(1.0, max(ambient, lvl))
            self._bar_levels.append(bar_val)

        self._tick += 1
        self._redraw()
        self._root.after(self.FRAME_MS, self._poll_and_animate)

    def _draw_capsule(
        self, x0: int, y0: int, w: int, h: int, pad: int, border_w: int, bg: str, border: str
    ) -> None:
        c = self._canvas
        d = h - 2 * pad
        r = d / 2

        # Outer border capsule
        c.create_oval(x0 + pad, y0 + pad, x0 + pad + d, y0 + pad + d, fill=border, outline=border)
        c.create_oval(x0 + w - pad - d, y0 + pad, x0 + w - pad, y0 + pad + d, fill=border, outline=border)
        c.create_rectangle(x0 + pad + r, y0 + pad, x0 + w - pad - r, y0 + pad + d, fill=border, outline=border)

        # Inner background capsule
        p2 = pad + border_w
        d2 = h - 2 * p2
        r2 = d2 / 2
        if d2 > 2:
            c.create_oval(x0 + p2, y0 + p2, x0 + p2 + d2, y0 + p2 + d2, fill=bg, outline=bg)
            c.create_oval(x0 + w - p2 - d2, y0 + p2, x0 + w - p2, y0 + p2 + d2, fill=bg, outline=bg)
            c.create_rectangle(x0 + p2 + r2, y0 + p2, x0 + w - p2 - r2, y0 + p2 + d2, fill=bg, outline=bg)

    def _redraw(self) -> None:
        c = self._canvas
        if c is None:
            return
        c.delete("all")

        bg, border, accent, text_color = self.STATE_STYLES.get(
            self._state, self.STATE_STYLES["idle"]
        )
        x0, y0, _x1, _y1 = self._capsule_bounds_in_canvas()
        w = self._current_w
        h = self._current_h
        cy = y0 + h // 2
        eased = self._ease_in_out(self._anim_progress)

        # Compact or mid-transition collapsing
        if eased < 0.72:
            self._draw_capsule(
                x0, y0, w, h,
                pad=self._s(1),
                border_w=self._s(1.5),
                bg=bg,
                border=border,
            )
            if eased <= 0.35:
                cx = x0 + w // 2
                dot_r = self._s(2.5)
                dot_x = cx - self._s(14)
                c.create_oval(
                    dot_x - dot_r, cy - dot_r, dot_x + dot_r, cy + dot_r,
                    fill=accent, outline=""
                )
                bar_h = self._s(1.5)
                c.create_rectangle(
                    cx - self._s(6), cy - bar_h, cx + self._s(16), cy + bar_h,
                    fill="#475569", outline=""
                )
            return

        # Fully (or nearly) expanded pill
        self._draw_capsule(
            x0, y0, w, h,
            pad=self._s(2),
            border_w=self._s(1.5),
            bg=bg,
            border=border,
        )

        bold_font = ("Segoe UI", -self._s(12), "bold")
        regular_font = ("Segoe UI", -self._s(11.5), "normal")

        if self._state == "listening":
            pulse = 1.0 + 0.25 * math.sin(self._tick * 0.16)
            dot_r = self._s(4.5) * pulse
            cx = x0 + self._s(20)
            c.create_oval(
                cx - dot_r, cy - dot_r, cx + dot_r, cy + dot_r,
                fill=accent, outline=""
            )
            c.create_text(
                x0 + self._s(33), cy,
                text="Listening",
                anchor="w",
                fill=text_color,
                font=bold_font,
            )

            bars_x0 = x0 + self._s(122)
            bar_w = self._s(3.5)
            gap = self._s(6)
            max_half_h = self._s(10)
            min_half_h = self._s(2.5)
            for idx, lvl in enumerate(self._bar_levels):
                bx = bars_x0 + idx * (bar_w + gap)
                half_h = max(min_half_h, int(min_half_h + lvl * (max_half_h - min_half_h)))
                c.create_rectangle(
                    bx, cy - half_h, bx + bar_w, cy + half_h,
                    fill="#38bdf8", outline=""
                )

        elif self._state in ("transcribing", "loading"):
            for i in range(3):
                phase = (self._tick // 10) % 3
                r = self._s(3.5) if i == phase else self._s(2)
                col = accent if i == phase else "#475569"
                cx = x0 + self._s(18 + i * 9)
                c.create_oval(cx - r, cy - r, cx + r, cy + r, fill=col, outline="")

            label = self._message or ("Loading model..." if self._state == "loading" else "Transcribing...")
            c.create_text(
                x0 + self._s(48), cy,
                text=label,
                anchor="w",
                fill=text_color,
                font=bold_font,
            )

        elif self._state in ("done", "warning", "error"):
            cx = x0 + self._s(20)
            dot_r = self._s(4.5)
            c.create_oval(cx - dot_r, cy - dot_r, cx + dot_r, cy + dot_r, fill=accent, outline="")
            default_labels = {
                "done": "Pasted!",
                "warning": "No speech detected",
                "error": "Error",
            }
            label = self._message or default_labels.get(self._state, "")
            c.create_text(
                x0 + self._s(33), cy,
                text=label[:24],
                anchor="w",
                fill=text_color,
                font=bold_font,
            )

        else:
            cx = x0 + self._s(20)
            dot_r = self._s(4)
            c.create_oval(cx - dot_r, cy - dot_r, cx + dot_r, cy + dot_r, fill=accent, outline="")
            hotkey_label = self.hotkey.upper().replace("+", " + ")
            label = f"Ready • {hotkey_label}"
            if len(label) > 22:
                label = label[:21] + "…"
            c.create_text(
                x0 + self._s(32), cy,
                text=label,
                anchor="w",
                fill=text_color,
                font=regular_font,
            )

            # Visible close (×) button on the right side of the expanded pill
            btn_cx, btn_cy, _ = self._close_button_center()
            btn_r = self._s(9)
            btn_bg = "#dc2626" if self._close_hovered else "#1e293b"
            btn_fg = "#ffffff" if self._close_hovered else "#94a3b8"
            c.create_oval(
                btn_cx - btn_r, btn_cy - btn_r, btn_cx + btn_r, btn_cy + btn_r,
                fill=btn_bg, outline=""
            )
            cross = self._s(3.2)
            stroke = max(1, self._s(1.5))
            c.create_line(
                btn_cx - cross, btn_cy - cross, btn_cx + cross, btn_cy + cross,
                fill=btn_fg, width=stroke, capstyle="round"
            )
            c.create_line(
                btn_cx - cross, btn_cy + cross, btn_cx + cross, btn_cy - cross,
                fill=btn_fg, width=stroke, capstyle="round"
            )
