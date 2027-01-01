"""Run once per separator, then with asr. See separate.md for local inputs."""

import sys
import time
from pathlib import Path

import numpy as np

from natural import distance, load, norm, rss


def corr(a, b):
    a = a - a.mean()
    b = b - b.mean()
    return float((a @ b) / max(1e-12, float(np.linalg.norm(a) * np.linalg.norm(b))))


def score(a, b):
    r2 = min(corr(a, b) ** 2, 1 - 1e-10)
    return 10 * np.log10(max(1e-10, r2) / (1 - r2))


def separate(name, rows):
    import onnxruntime as rt

    rt.disable_telemetry_events()
    from scipy.signal import resample_poly

    opt = rt.SessionOptions()
    opt.intra_op_num_threads = 2
    opt.inter_op_num_threads = 1
    model = rt.InferenceSession(name + ".onnx", opt, providers=["CPUExecutionProvider"])
    bg = list(map(load, rows[4:12]))
    for i, a in enumerate(rows[:4]):
        x = load(a)
        rng = np.random.default_rng(42 + i)
        n = sum(np.resize(np.roll(v, rng.integers(len(v))), x.shape) for v in bg)
        for kind, b, db in [("crowd", n, 5), ("quiet", bg[i][: len(x)], -5)]:
            y = (x + b * 0.04 / np.std(b) * 10 ** (-db / 20)).astype("f")
            t = time.perf_counter()
            audio = resample_poly(y, 1, 2) if name == "wsj" else y
            z = model.run(None, {model.get_inputs()[0].name: audio[None]})[0][0]
            assert z.shape[1] == 2 and np.isfinite(z).all()
            if name == "wsj":
                z = resample_poly(z, 2, 1, axis=0)
            z = np.pad(z, ((0, len(y) - len(z)), (0, 0)))
            # Runtime choice uses the observed mixture only.
            chosen = int(np.argmax([abs(corr(y, v)) for v in z.T]))
            pred = z[:, chosen]
            pred = pred * 0.04 / max(float(pred.std()), 1e-8) * np.sign(corr(pred, y))
            elapsed = time.perf_counter() - t
            gains = [float(score(x, v) - score(x, y)) for v in z.T]
            print(
                name,
                i,
                kind,
                chosen,
                round(gains[chosen], 3),
                round(max(gains), 3),
                round(elapsed, 3),
                round(rss(), 1),
                flush=True,
            )
            if kind == "crowd":
                np.save(f"{name}{i}.npy", np.clip(pred, -1, 1))


def asr(rows, names):
    from faster_whisper import WhisperModel

    m = WhisperModel("model", device="cpu", compute_type="int8", cpu_threads=4)
    for i, a in enumerate(rows[:4]):
        ref = norm(a[3])
        for name in names:
            seg, _ = m.transcribe(
                np.load(f"{name}{i}.npy"),
                language="fa",
                beam_size=1,
                temperature=0,
                condition_on_previous_text=False,
                max_new_tokens=128,
            )
            hyp = norm("".join(t.text for t in seg))
            print(name, i, len(ref), distance(ref, hyp), flush=True)


if __name__ == "__main__":
    from offline import restrict

    restrict()
    lookup = {
        s.split("\t")[1]: s.split("\t") for s in Path("fa.tsv").read_text().splitlines()
    }
    rows = [lookup[f] for f in Path("cases.txt").read_text().splitlines()]
    if sys.argv[1] == "asr":
        asr(rows, sys.argv[2:])
    else:
        separate(sys.argv[1], rows)
