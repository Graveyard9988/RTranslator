import unittest

import numpy as np

from crowd import expand


class ExpanderTest(unittest.TestCase):
    def test_silence_and_constant_level(self):
        for level in (0, 0.02):
            clip = np.full(32013, level, dtype="f")
            np.testing.assert_array_equal(expand(clip), clip)

    def test_protects_burst_and_preserves_partial_frame(self):
        clip = np.full(32013, 0.02, dtype="f")
        clip[10000:18000] = 0.2
        original = clip.copy()
        result = expand(clip)
        self.assertEqual(len(result), len(clip))
        self.assertTrue(np.all(np.isfinite(result)))
        np.testing.assert_array_equal(clip, original)
        np.testing.assert_array_equal(result[10000:18000], original[10000:18000])
        self.assertLess(float(result[4000]), 0.015)
        self.assertTrue(np.all(np.abs(result) <= np.abs(original)))


if __name__ == "__main__":
    unittest.main()
