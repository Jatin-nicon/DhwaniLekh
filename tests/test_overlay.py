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


if __name__ == "__main__":
    unittest.main()
