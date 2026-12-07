"""
Unit tests for FloatingStatusOverlay state queue, smooth animation, and audio level clamping.
"""

import unittest

from dhwanilekh.overlay import FloatingStatusOverlay


class TestFloatingStatusOverlay(unittest.TestCase):
    def test_initial_state_and_position(self):
        overlay = FloatingStatusOverlay(hotkey="ctrl+space", position="top")
        self.assertEqual(overlay._state, "idle")
        self.assertEqual(overlay.position, "top")
        self.assertFalse(overlay.is_expanded())
        self.assertEqual(
            overlay._current_dimensions(),
            (overlay.COMPACT_WIDTH, overlay.COMPACT_HEIGHT),
        )

        invalid_pos = FloatingStatusOverlay(position="left")
        self.assertEqual(invalid_pos.position, "bottom")

    def test_hover_and_active_smooth_animation(self):
        overlay = FloatingStatusOverlay()
        self.assertFalse(overlay.is_expanded())

        overlay._hovered = True
        self.assertTrue(overlay.is_expanded())

        # Step halfway through animation duration (~0.12s of 0.24s)
        overlay._advance_animation(overlay.ANIM_DURATION_SEC * 0.5)
        mid_w, mid_h = overlay._current_dimensions()
        self.assertGreater(mid_w, overlay.COMPACT_WIDTH)
        self.assertLess(mid_w, overlay.EXPANDED_WIDTH)
        self.assertGreater(mid_h, overlay.COMPACT_HEIGHT)
        self.assertLess(mid_h, overlay.EXPANDED_HEIGHT)

        # Finish expanding
        overlay._advance_animation(overlay.ANIM_DURATION_SEC)
        self.assertEqual(
            overlay._current_dimensions(),
            (overlay.EXPANDED_WIDTH, overlay.EXPANDED_HEIGHT),
        )

        # Leave hover -> smoothly collapses back
        overlay._hovered = False
        overlay._advance_animation(overlay.ANIM_DURATION_SEC)
        self.assertEqual(
            overlay._current_dimensions(),
            (overlay.COMPACT_WIDTH, overlay.COMPACT_HEIGHT),
        )

        # Active state triggers expansion
        overlay._state = "listening"
        self.assertTrue(overlay.is_expanded())

    def test_push_audio_level_clamping(self):
        overlay = FloatingStatusOverlay()
        overlay.push_audio_level(0.45)
        self.assertAlmostEqual(overlay._latest_level, 0.45)

        overlay.push_audio_level(5.0)
        self.assertEqual(overlay._latest_level, 1.0)

        overlay.push_audio_level(-0.5)
        self.assertEqual(overlay._latest_level, 0.0)

    def test_set_state_enqueues_events(self):
        overlay = FloatingStatusOverlay()
        overlay.set_state("listening")
        overlay.set_state("transcribing", "Transcribing...")
        overlay.set_state("done", "Pasted!")

        evt1 = overlay._event_queue.get_nowait()
        evt2 = overlay._event_queue.get_nowait()
        evt3 = overlay._event_queue.get_nowait()

        self.assertEqual((evt1.state, evt1.message), ("listening", ""))
        self.assertEqual((evt2.state, evt2.message), ("transcribing", "Transcribing..."))
        self.assertEqual((evt3.state, evt3.message), ("done", "Pasted!"))

    def test_close_button_hit_testing_and_quit_click(self):
        toggled = []
        quit_called = []
        overlay = FloatingStatusOverlay(
            on_toggle=lambda: toggled.append(True),
            on_quit=lambda: quit_called.append(True),
        )
        overlay._win_w = overlay.EXPANDED_WIDTH
        overlay._win_h = overlay.EXPANDED_HEIGHT

        # Compact state -> close button not visible
        self.assertFalse(overlay._is_close_button_visible())

        # Expanded idle state -> close button visible on right
        overlay._hovered = True
        overlay._advance_animation(overlay.ANIM_DURATION_SEC)
        self.assertTrue(overlay._is_close_button_visible())

        btn_cx, btn_cy, _ = overlay._close_button_center()
        self.assertTrue(overlay._is_point_in_close_button(btn_cx, btn_cy))
        self.assertFalse(overlay._is_point_in_close_button(20, btn_cy))

        class _Evt:
            def __init__(self, x, y):
                self.x = x
                self.y = y

        # Clicking body toggles; clicking close button quits
        overlay._on_mouse_up(_Evt(20, btn_cy))
        self.assertEqual(len(toggled), 1)
        self.assertEqual(len(quit_called), 0)

        overlay._on_mouse_up(_Evt(btn_cx, btn_cy))
        self.assertEqual(len(toggled), 1)
        self.assertEqual(len(quit_called), 1)


if __name__ == "__main__":
    unittest.main()
