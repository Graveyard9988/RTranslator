# Persian speech in overlapping voices

Development probe only. Android code is unchanged. The four target recordings are the shortest distinct prompts in a partial sample of the FLEURS Persian test archive (first 46 complete files). The next eight distinct prompts form the background. All clips are labelled male. Recordings may share speakers. This is read speech with simulated crowd noise, not a field test.

At +5 dB target-to-background ratio, CPU Whisper Small INT8 gave the following normalized character edit counts. Clean refers to the source before mixing.

| Clip | Characters | Clean | Mixed | Expander | DTLN |
|---|---:|---:|---:|---:|---:|
| 0 | 53 | 9 | 16 | 16 | 24 |
| 1 | 89 | 13 | 39 | 37 | 67 |
| 2 | 77 | 13 | 33 | 30 | 58 |
| 3 | 71 | 12 | 54 | 54 | 60 |
| Total | 290 | 47 | 142 | 137 | 209 |
| Error rate | | 16.2% | 49.0% | 47.2% | 72.1% |

DTLN increased errors on every mixture. The expander saved five edits on two recordings. Neither result establishes speaker separation. Do not enable either automatically based on this sample.

DTLN graphs total 3,968,247 bytes. A warmed single-thread ONNX CPU run took 2.224 s for 42.18 s of audio excluding I/O and transcription. Linux Python peak RSS was 41.2 MiB before sessions, 59.1 MiB after warmup and 77.5 MiB including test buffers. These measurements do not predict Android latency, memory or battery use.

## Reproduction

Run in qa/ with Python 3.12, FFmpeg, NumPy 2.3.5, onnxruntime 1.32.0, faster-whisper 1.2.1 and CTranslate2 4.9.5. No recordings or weights are bundled.

- [Google FLEURS](https://huggingface.co/datasets/google/fleurs/tree/main/data/fa_ir) Persian test.tsv as fa.tsv and listed WAV files from audio/test.tar.gz under audio/test/.
- [DTLN](https://github.com/breizhn/DTLN/tree/master/pretrained_model) model_1.onnx and model_2.onnx as m1.onnx and m2.onnx.
- [Systran Whisper Small](https://huggingface.co/Systran/faster-whisper-small) in model/.

```sh
python -m unittest test_natural
python natural.py prepare
python natural.py asr
python natural.py expanded
```

Preparation writes local case arrays. Do not commit generated audio. Recognition prints case index, condition, reference length and edits. The scoring function removes punctuation and spaces and normalizes Arabic kaf and yeh.

SHA256 inputs

```
22b91cae3855e5a0620e66a917ca6c82c58db0e842c770f58d86751c5e8d4ae3  m1.onnx
e20c92f9233fccf29cddf86970d0d0161a03aebccc26d6f4d5639c4d5ec2e639  m2.onnx
2f96b4df444a63964e689db45ce9445c9759b41578d010a5f758dbd29b004579  fa.tsv
3e305921506d8872816023e4c273e75d2419fb89b24da97b4fe7bce14170d671  model/model.bin
```
