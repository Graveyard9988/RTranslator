"""Run from the repo root with Python 3.12, numpy, faster-whisper 1.2.1,
JDK 17, ffmpeg and espeak-ng 1.52.0. Pass a local faster-whisper-small
directory or allow the first run to download the model. Synthetic regression
probe only. This does not measure Android microphone or platform suppression.
"""

import re
import subprocess as sp
import sys
import unicodedata
from pathlib import Path
from tempfile import TemporaryDirectory

import numpy as np
from faster_whisper import WhisperModel

BACKGROUND = {
    "fr": "Je voudrais un billet pour demain matin.",
    "de": "Wo kann ich die Fahrkarte kaufen?",
    "it": "A che ora arriva il prossimo treno?",
    "es": "Quisiera pedir una taza de café por favor.",
    "tr": "Yarın sabah istasyona gitmek istiyorum.",
    "nl": "Ik wil graag weten hoe laat de trein vertrekt.",
    "sv": "Kan du visa mig vägen till stationen?",
    "pt": "Preciso de uma passagem de volta para casa.",
}
TARGETS = {
    "fa": [
        "لطفا کمی آرام تر صحبت کنید",
        "نزدیک ترین ایستگاه قطار کجاست",
        "می خواهم به فرودگاه بروم",
        "قیمت این بلیط چقدر است",
    ],
    "en": [
        "Please speak a little more slowly",
        "Where is the nearest train station",
        "I would like to go to the airport",
        "How much does this ticket cost",
    ],
}
PACKAGE = "nie.translator.rtranslator.voice_translation.neural_networks.voice"
BRIDGE = f"""package {PACKAGE};
import java.nio.*;
import java.nio.file.*;
class Probe {{
    public static void main(String[] args) throws Exception {{
        byte[] bytes = Files.readAllBytes(Path.of(args[0]));
        FloatBuffer buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer();
        float[] samples = new float[buffer.capacity()];
        buffer.get(samples);
        SpeechDenoiser.clean(samples);
        buffer.rewind();
        buffer.put(samples);
        Files.write(Path.of(args[1]), bytes);
    }}
}}
"""


def synth(lang, phrase, directory):
    wav = directory / "voice.wav"
    sp.run(["espeak-ng", "-v", lang, "-w", wav, phrase], check=True)
    x = np.frombuffer(
        sp.check_output(
            [
                "ffmpeg",
                "-loglevel",
                "error",
                "-i",
                wav,
                "-ar",
                "16000",
                "-f",
                "f32le",
                "-",
            ]
        ),
        "<f4",
    )
    return x / np.std(x) * 0.06


def norm(s):
    return re.sub(
        r"[^a-zآ-ی]",
        "",
        unicodedata.normalize("NFKC", s.lower()).replace("ي", "ی").replace("ك", "ک"),
    )


def dist(a, b):
    d = list(range(len(b) + 1))
    for c in a:
        r = [d[0] + 1]
        for j, k in enumerate(b):
            r.append(min(r[-1] + 1, d[j + 1] + 1, d[j] + (c != k)))
        d = r
    return d[-1]


def run(directory, model):
    bridge = directory / "Probe.java"
    bridge.write_text(BRIDGE)
    source = (
        Path("app/src/main/java") / PACKAGE.replace(".", "/") / "SpeechDenoiser.java"
    )
    sp.run(["javac", "-d", directory, source, bridge], check=True)
    raw, filtered = directory / "raw", directory / "filtered"
    bg = [synth(lang, BACKGROUND[lang], directory) for lang in sorted(BACKGROUND)]
    for lang, phrases in TARGETS.items():
        for i, phrase in enumerate(phrases):
            x = synth(lang, phrase, directory)
            rng = np.random.default_rng(42 + i)
            noise = sum(
                np.resize(np.roll(v, rng.integers(len(v))), x.shape) for v in bg
            )
            cases = [("clean", None, None)] + [
                ("crowd", db, noise) for db in (10, 5, 0)
            ]
            cases.extend(("steady", db, rng.normal(size=len(x))) for db in (5, 15))
            for kind, db, noise in cases:
                y = (
                    x
                    if db is None
                    else x + noise * 0.06 / np.std(noise) * 10 ** (-db / 20)
                )
                y.astype("<f4").tofile(raw)
                sp.run(
                    ["java", "-cp", directory, PACKAGE + ".Probe", raw, filtered],
                    check=True,
                )
                unchanged = raw.read_bytes() == filtered.read_bytes()
                if unchanged != (kind != "steady"):
                    raise AssertionError(
                        (lang, i, kind, db, "unexpected filter decision")
                    )
                if model is None:
                    continue
                errors = []
                for path in [raw, filtered]:
                    if errors and unchanged:
                        errors.append(errors[0])
                        continue
                    segments, _ = model.transcribe(
                        np.fromfile(path, "<f4"),
                        language=lang,
                        beam_size=1,
                        temperature=0,
                        condition_on_previous_text=False,
                        max_new_tokens=45,
                    )
                    errors.append(
                        dist(norm(phrase), norm("".join(t.text for t in segments)))
                    )
                print(
                    lang,
                    i,
                    kind,
                    "-" if db is None else db,
                    len(norm(phrase)),
                    *errors,
                    flush=True,
                )


if __name__ == "__main__":
    model = (
        None
        if sys.argv[1:] == ["--gate-only"]
        else WhisperModel(
            sys.argv[1] if len(sys.argv) > 1 else "small",
            device="cpu",
            compute_type="int8",
            cpu_threads=5,
        )
    )
    print("language phrase background SNR_dB reference_chars raw_edits filtered_edits")
    with TemporaryDirectory() as tmp:
        run(Path(tmp), model)
