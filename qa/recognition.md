# Paired recognition check for 41bd770

Run `python qa/recognition.py` from this branch. The Java fallback runs on each utterance before decoding. Both inputs use the same fixed language, greedy decoder and 45-token limit. Four eSpeak NG 1.52.0 phrases per language, with a clean control and three mixes of eight other synthetic voices per phrase. The noisy row pools only the three mixes. The score counts character edits divided by total reference length after the normalization in the script. Lower is better. Insertions can push this above 100%.

Local CPU run using Systran/faster-whisper-small (model.bin SHA256 3e305921506d8872816023e4c273e75d2419fb89b24da97b4fe7bce14170d671), INT8, faster-whisper 1.2.1, CTranslate2 4.9.5 and NumPy 2.3.5. This is a separate decoder from the Android app.

| Language | SNR (dB) | Reference characters | Raw edits (CER) | Filtered edits (CER) | Better/same/worse |
|---|---|---:|---:|---:|---:|
| fa | clean | 84 | 30 (35.7%) | 36 (42.9%) | 0/1/3 |
| fa | 10 | 84 | 64 (76.2%) | 66 (78.6%) | 1/1/2 |
| fa | noisy | 252 | 221 (87.7%) | 245 (97.2%) | 1/5/6 |
| fa | 5 | 84 | 70 (83.3%) | 82 (97.6%) | 0/1/3 |
| fa | 0 | 84 | 87 (103.6%) | 97 (115.5%) | 0/3/1 |
| en | clean | 108 | 0 (0.0%) | 0 (0.0%) | 0/4/0 |
| en | 10 | 108 | 2 (1.9%) | 5 (4.6%) | 0/3/1 |
| en | noisy | 324 | 110 (34.0%) | 75 (23.1%) | 2/8/2 |
| en | 5 | 108 | 0 (0.0%) | 2 (1.9%) | 0/3/1 |
| en | 0 | 108 | 108 (100.0%) | 68 (63.0%) | 2/2/0 |

The filter hurt Persian even in quiet. The English aggregate gain came from two 0 dB cases with empty raw transcripts. Audio quality alone cannot establish recognition accuracy. Keep this experimental pending real speakers, the Android decoder and physical microphones. No platform suppressor was involved.
