# Software fallback check at 76e75bc

Run `python qa/recognition.py --gate-only` for the 48 filter decisions or `python qa/recognition.py /path/to/faster-whisper-small` to include transcription. See the script for prerequisites. Both languages use the same filter. Checks cover four synthesized phrases per language and six conditions per phrase. These fixtures inform development, so results are descriptive only.

In eight clean and 24 eight-voice mixes (0/5/10 dB), output was byte-identical to input. This avoids the [earlier Persian regression](https://github.com/Graveyard9988/RTranslator/blob/a5f8df08255d4b599912f4d1d2170be762d5cf01/qa/recognition.md) but also gives up the earlier English gains. No speaker separation. For unchanged input we reuse the raw transcript.

For stationary Gaussian noise, all 16 clips were processed. Mean waveform SNR gain was 4.59 dB at 5 dB input and 3.50 dB at 15 dB input. CPU Whisper Small INT8 (faster-whisper 1.2.1, eSpeak NG 1.52.0) produced the following character edits and error rates. Fewer edits are better.

| Language | Input dB | Characters | Raw | Filtered |
|---|---:|---:|---:|---:|
| Persian | 5 | 84 | 81 (96.4%) | 78 (92.9%) |
| Persian | 15 | 84 | 54 (64.3%) | 48 (57.1%) |
| English | 5 | 108 | 19 (17.6%) | 5 (4.6%) |
| English | 15 | 108 | 4 (3.7%) | 15 (13.9%) |

One English utterance at 15 dB regressed by 12 edits. Persian errors remain high. Real voices, physical microphones, platform effects and Android recognition still require separate testing.
