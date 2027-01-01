"""Offline evaluation only. Never persist embeddings or decoded speech."""

from offline import restrict

if __name__ == "__main__":
    restrict()

import resource
import subprocess
import sys
import time

import numpy as np
from scipy.signal import resample_poly


def cosine(a, b):
    return float(a @ b) / max(float(np.linalg.norm(a) * np.linalg.norm(b)), 1e-12)


def choose(scores):
    ranked = np.argsort(scores)
    first, second = ranked[-1], ranked[-2]
    if scores[first] < 0.4 or scores[first] - scores[second] < 0.1:
        return -1
    return int(first)


def assign(a, b):
    # Decline ambiguous assignments and collisions. Never guess by elimination.
    if not np.isfinite([a, b]).all():
        return None
    ids = []
    for scores in [a, b]:
        idx = int(np.argmax(scores))
        if scores[idx] < 0.55 or scores[idx] - scores[1 - idx] < 0.15:
            return None
        ids.append(idx)
    return tuple(ids) if ids[0] != ids[1] else None


def clips(holdout):
    import pyarrow.parquet as pq

    table = pq.read_table("sample.parquet", columns=["client_id", "sentence", "audio"])
    groups = {}
    for row in table.to_pylist():
        group = groups.setdefault(row["client_id"], {})
        if len(group) >= (3 if holdout else 2) or row["sentence"] in group:
            continue
        data = subprocess.check_output(
            [
                "ffmpeg",
                "-loglevel",
                "error",
                "-i",
                "pipe:0",
                "-ar",
                "16000",
                "-ac",
                "1",
                "-f",
                "f32le",
                "-",
            ],
            input=row["audio"]["bytes"],
        )
        x = np.frombuffer(data, "<f4")
        if len(x) < 48000:
            continue
        peak = np.max(abs(x))
        if not peak:
            continue
        start = max(0, np.argmax(abs(x) > 0.04 * peak) - 1600)
        x = x[min(start, len(x) - 48000) :][:48000]
        if x.std() > 0.0001:
            group[row["sentence"]] = x * 0.04 / x.std()
    assert len(groups) == 10 and all(
        len(g) == (3 if holdout else 2) for g in groups.values()
    )
    return [(list(g.values())[0], list(g.values())[-1]) for g in groups.values()]


def run():
    import onnxruntime as rt

    rt.disable_telemetry_events()
    import kaldi_native_fbank as k

    holdout = "--holdout" in sys.argv
    pairs = clips(holdout)
    opt = rt.SessionOptions()
    opt.intra_op_num_threads = 2
    opt.inter_op_num_threads = 1

    def model(f):
        return rt.InferenceSession(f, opt, providers=["CPUExecutionProvider"])

    encoder = model("embed.onnx")

    def embed(x):
        cfg = k.FbankOptions()
        cfg.frame_opts.dither = 0
        cfg.mel_opts.num_bins = 80
        fb = k.OnlineFbank(cfg)
        fb.accept_waveform(16000, (x * 32768).tolist())
        fb.input_finished()
        features = np.array(
            [fb.get_frame(i) for i in range(fb.num_frames_ready)], dtype="f"
        )
        features -= features.mean(axis=0)
        return encoder.run(None, {"x": features[None]})[0].ravel()

    t = time.perf_counter()
    refs = [embed(a) for a, b in pairs]
    clean = [embed(b) for a, b in pairs]
    print(
        "clean_top1",
        sum(np.argmax([cosine(x, v) for v in refs]) == i for i, x in enumerate(clean)),
        "embedding_seconds",
        time.perf_counter() - t,
        flush=True,
    )
    sep = model("wsj.onnx")
    for i, (_, a) in enumerate(pairs):
        j = (i + (3 if holdout else 1)) % 10
        b = pairs[j][1]
        y = (a * 10 ** (-5 / 20) + b).astype("f")
        t = time.perf_counter()
        z = sep.run(None, {sep.get_inputs()[0].name: resample_poly(y, 1, 2)[None]})[0][
            0
        ]
        z = resample_poly(z, 2, 1, axis=0).T
        assert z.shape == (2, len(y)) and np.isfinite(z).all()
        vectors = [embed(v * 0.04 / max(v.std(), 1e-8)) for v in z]
        elapsed = time.perf_counter() - t
        loud = int(np.argmax([abs(cosine(y, v)) for v in z]))

        def match(index, vectors=vectors):
            return [cosine(refs[index], v) for v in vectors]

        sa, sb = match(i), match(j)
        oracle = int(np.argmax([abs(cosine(a, v)) for v in z]))
        strong = int(np.argmax([abs(cosine(b, v)) for v in z]))
        unknown = sum(choose(match(h)) != -1 for h in range(10) if h not in [i, j])
        assignment = assign(sa, sb)
        decision = (
            "skip"
            if assignment is None
            else ("ok" if assignment == (oracle, strong) else "wrong")
        )
        false_pairs = sum(
            assign(match(h), sb) is not None for h in range(10) if h not in [i, j]
        )
        print(
            i,
            oracle,
            strong,
            loud,
            np.argmax(sa),
            choose(sa),
            choose(sb),
            unknown,
            decision,
            false_pairs,
            round(elapsed, 3),
            round(resource.getrusage(resource.RUSAGE_SELF).ru_maxrss / 1024, 1),
            flush=True,
        )


if __name__ == "__main__":
    run()
