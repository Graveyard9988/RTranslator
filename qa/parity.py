"""Compile CrowdProbe.java and run this script in qa/ with espeak-ng on PATH."""

import subprocess
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np

from crowd import BACKGROUND, TARGETS, expand, synth


def compare(y):
    raw = subprocess.check_output(
        ["java", "CrowdProbe"], input=y.astype("<f4").tobytes()
    )
    actual = np.frombuffer(raw, "<f4")
    np.testing.assert_allclose(actual, expand(y), atol=1e-6, rtol=0)


with TemporaryDirectory() as folder:
    tmp = Path(folder)
    bg = [synth(l, BACKGROUND[l], tmp) for l in sorted(BACKGROUND)]
    for l, phrases in TARGETS.items():
        for i, s in enumerate(phrases):
            x = synth(l, s, tmp)
            compare(x)
            rng = np.random.default_rng(42 + i)
            noise = sum(
                np.resize(np.roll(v, rng.integers(len(v))), x.shape) for v in bg
            )
            for db in [10, 5, 0]:
                compare(
                    (x + noise * 0.06 / np.std(noise) * 10 ** (-db / 20)).astype("f")
                )
print("32 cases passed")
