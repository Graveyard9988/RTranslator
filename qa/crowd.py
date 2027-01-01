"""Experimental single-channel expander for synthetic crowd evaluation only.
Run next to recognition.py with a local faster-whisper-small directory as argument.
"""

import sys
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np

from recognition import BACKGROUND, TARGETS, WhisperModel, dist, norm, synth


def expand(y):
    # 20 ms frames, short lookahead and hangover to protect word edges
    frames = np.pad(y, (0, (-len(y)) % 320)).reshape(-1, 320)
    rms = np.sqrt(np.mean(frames**2, axis=1))
    low, high = np.quantile(rms, [0.25, 0.9])
    if low < 0.001 or high < 1.6 * low:
        return y
    peak = np.max(
        np.lib.stride_tricks.sliding_window_view(np.pad(rms, (3, 2)), 6), axis=1
    )
    gain = 0.45 + 0.55 * np.clip((peak - low) / (high - low), 0, 1)
    return (
        y * np.interp(np.arange(len(y)), 160 + 320 * np.arange(len(gain)), gain)
    ).astype("f")


def run(tmp, model):
    bg = [synth(l, BACKGROUND[l], tmp) for l in sorted(BACKGROUND)]
    for i in range(4):
        for l in TARGETS:
            phrase = TARGETS[l][i]
            x = synth(l, phrase, tmp)
            rng = np.random.default_rng(42 + i)
            noise = sum(
                np.resize(np.roll(v, rng.integers(len(v))), x.shape) for v in bg
            )
            for db in [10, 5, 0]:
                y = (x + noise * 0.06 / np.std(noise) * 10 ** (-db / 20)).astype("f")
                z = expand(y)
                edits = []
                for clip in [y, z]:
                    if edits and np.array_equal(y, z):
                        edits.append(edits[0])
                        continue
                    seg, _ = model.transcribe(
                        clip,
                        language=l,
                        beam_size=1,
                        temperature=0,
                        condition_on_previous_text=False,
                        max_new_tokens=45,
                    )
                    edits.append(dist(norm(phrase), norm("".join(t.text for t in seg))))
                improvement = 10 * np.log10(np.sum((x - y) ** 2) / np.sum((x - z) ** 2))
                print(
                    l,
                    i,
                    db,
                    len(norm(phrase)),
                    *edits,
                    round(float(improvement), 3),
                    flush=True,
                )


if __name__ == "__main__":
    with TemporaryDirectory() as tmp:
        run(
            Path(tmp),
            WhisperModel(sys.argv[1], device="cpu", compute_type="int8", cpu_threads=5),
        )
