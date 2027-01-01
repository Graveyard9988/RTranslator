# Foreground level experiment

This branch is for offline QA only. The Android app is unchanged. The expander reduces quieter intervals with a 60 ms hold and 40 ms lookahead. It cannot identify a speaker and can suppress a quiet target. Its suitability alongside the existing filter is untested.

From qa/ with the dependencies in recognition.py and JDK 17 or newer, run:

```sh
python -m unittest test_crowd
javac CrowdProbe.java
python parity.py
python crowd.py /path/to/faster-whisper-small
```

Java and Python agreed within 1e-6 absolute sample error for 8 clean and 24 mixed clips. The synthetic sources and CPU decoder match recognition.md. Each language has only four unique target sentences. These are development fixtures, not a held-out evaluation.

| Language | Raw CER | Expanded CER | Better / same / worse | Mean waveform SNR change |
|---|---:|---:|---:|---:|
| Persian | 221/252 (87.7%) | 206/252 (81.7%) | 6 / 4 / 2 | +1.37 dB |
| English | 110/324 (34.0%) | 84/324 (25.9%) | 3 / 9 / 0 | +1.20 dB |

At 0 dB Persian CER was still 100%. Insertions can drive edit rates above 100%. Evaluate natural speech, including a quieter target, and device audio before considering app integration.

```text
lang phrase input_dB characters raw_edits expanded_edits SNR_gain_dB
fa 0 10 21 7 7 1.502
fa 0 5 21 11 13 1.987
fa 0 0 21 21 20 1.73
en 0 10 28 0 0 0.936
en 0 5 28 0 0 1.064
en 0 0 28 28 15 0.996
fa 1 10 25 25 16 1.298
fa 1 5 25 25 22 1.388
fa 1 0 25 25 26 1.089
en 1 10 29 0 0 1.191
en 1 5 29 0 0 1.448
en 1 0 29 29 29 1.139
fa 2 10 20 20 20 1.361
fa 2 5 20 20 18 1.482
fa 2 0 20 21 20 1.527
en 2 10 26 0 0 1.061
en 2 5 26 0 0 1.022
en 2 0 26 26 26 0.842
fa 3 10 18 12 12 0.917
fa 3 5 18 14 14 1.093
fa 3 0 18 20 18 1.1
en 3 10 25 2 0 1.477
en 3 5 25 0 0 1.63
en 3 0 25 25 14 1.544
```
