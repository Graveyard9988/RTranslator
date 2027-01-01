import resource
import subprocess
import sys
import time
import unicodedata
from pathlib import Path

import numpy as np


def rss():
    return resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024


def load(a):
    b = subprocess.check_output(
        [
            "ffmpeg",
            "-loglevel",
            "error",
            "-i",
            "audio/test/" + a[1],
            "-f",
            "f32le",
            "-ar",
            "16000",
            "-ac",
            "1",
            "-",
        ]
    )
    x = np.frombuffer(b, "<f4")
    assert len(x) == int(a[5])
    return x / np.std(x) * 0.04


def process(x, models):
    states = [np.zeros((1, 2, 128, 2), "f") for _ in models]

    def call(i, f):
        m = models[i]
        v, w = m.get_inputs()
        out, states[i] = m.run(
            None, {v.name: f.astype("f")[None, None, :], w.name: states[i]}
        )
        return out.ravel()

    padded = np.pad(x, (384, 512))
    result = np.zeros_like(padded)
    for k in range(0, len(padded) - 511, 128):
        spec = np.fft.rfft(padded[k : k + 512])
        frame = np.fft.irfft(spec * call(0, abs(spec)))
        result[k : k + 512] += call(1, frame)
    return result[384 : 384 + len(x)]


def prepare(rows):
    import onnxruntime as rt

    opts = rt.SessionOptions()
    opts.intra_op_num_threads = 1
    opts.inter_op_num_threads = 1
    start = rss()
    models = [
        rt.InferenceSession(f"m{i}.onnx", opts, providers=["CPUExecutionProvider"])
        for i in [1, 2]
    ]
    process(np.zeros(16000, "f"), models)
    print("RSS MiB", start, rss(), flush=True)
    bg = list(map(load, rows[4:12]))
    for i, a in enumerate(rows[:4]):
        x = load(a)
        rng = np.random.default_rng(42 + i)
        n = sum(np.resize(np.roll(v, rng.integers(len(v))), x.shape) for v in bg)
        y = (x + n * 0.04 / np.std(n) * 10 ** (-5 / 20)).astype("f")
        t = time.perf_counter()
        z = process(y, models)
        elapsed = time.perf_counter() - t
        assert np.isfinite(z).all()

        def score(v, x=x):
            p = x * (x @ v) / (x @ x)
            return 10 * np.log10(np.sum(p * p) / np.sum((v - p) ** 2))

        print(i, len(x) / 16000, elapsed, score(y), score(z), rss(), flush=True)
        np.savez(f"case{i}", clean=x, raw=y, dtln=z)


def norm(s):
    s = unicodedata.normalize("NFKC", s).replace("ي", "ی").replace("ك", "ک")
    return "".join(c for c in s if c.isalnum())


def distance(a, b):
    d = list(range(len(b) + 1))
    for c in a:
        r = [d[0] + 1]
        for j, k in enumerate(b):
            r.append(min(r[-1] + 1, d[j + 1] + 1, d[j] + (c != k)))
        d = r
    return d[-1]


def recognize(rows):
    from faster_whisper import WhisperModel

    m = WhisperModel("model", device="cpu", compute_type="int8", cpu_threads=4)
    for i, a in enumerate(rows[:4]):
        ref = norm(a[3])
        data = np.load(f"case{i}.npz")
        for key in ["expanded"] if sys.argv[1] == "expanded" else data.files:
            if key == "expanded":
                from crowd import expand

                clip = expand(data["raw"])
            else:
                clip = data[key]
            seg, _ = m.transcribe(
                clip,
                language="fa",
                beam_size=1,
                temperature=0,
                condition_on_previous_text=False,
                max_new_tokens=128,
            )
            hyp = norm("".join(t.text for t in seg))
            print(i, key, len(ref), distance(ref, hyp), flush=True)


if __name__ == "__main__":
    lookup = {
        s.split("\t")[1]: s.split("\t") for s in Path("fa.tsv").read_text().splitlines()
    }
    rows = [lookup[f] for f in Path("cases.txt").read_text().splitlines()]
    if sys.argv[1] == "prepare":
        prepare(rows)
    else:
        recognize(rows)
