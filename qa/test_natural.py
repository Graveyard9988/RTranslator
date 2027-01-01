import unittest

import numpy as np

from natural import distance, norm, process


class Echo:
    def get_inputs(self):
        return [type("Input", (), {"name": name}) for name in ("signal", "state")]

    def run(self, outputs, inputs):
        x = inputs["signal"]
        y = np.ones_like(x) if x.shape[-1] == 257 else x / 4
        return y, inputs["state"]


class TestProbe(unittest.TestCase):
    def test_alignment(self):
        for size in [1, 128, 4097, 16000]:
            x = np.random.default_rng(42).standard_normal(size).astype("f")
            np.testing.assert_allclose(process(x, [Echo(), Echo()]), x, atol=1e-6)

    def test_normalization(self):
        self.assertEqual(norm("كي؟"), "کی")
        self.assertEqual(distance("سلام", "سلم"), 1)
