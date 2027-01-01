# Offline Persian separation probe

This is a research branch. No app changes or audio files are included. Use the same four read utterances, eight background recordings and decoder as [the baseline](natural.md). A recording is not necessarily a distinct speaker. Results describe this small all-male sample only.

| Processing | Character edits / 290 | CER | Peak process RSS (MiB) |
|---|---:|---:|---:|
| Unprocessed mixture | 142 | 49.0% | — |
| Earlier expander | 137 | 47.2% | — |
| SepFormer WSJ02Mix INT8 | 158 | 54.5% | 874.3 |
| SepFormer WHAMR 16k | 172 | 59.3% | 2285.3 |

The crowd condition mixes eight background clips at a combined +5 dB target-to-background ratio. The selector maximizes absolute correlation with the mixture, without reference audio. In the crowd cases it picked the higher target SI-SDR track on all four clips per model, yet recognition got worse overall. The 8 kHz model also requires resampling.

In a separate stress test (quiet), a single competing recording exceeds the target by 5 dB. The selector missed the better target channel in 4/4 WSJ cases and 3/4 WHAMR cases. The selected track lost SI-SDR in all eight runs. Best-channel scores use the clean reference for diagnosis only. A louder bystander can be transcribed instead of the intended person. Neither model is recommended for automatic activation.

## Reproduction

From qa/ on Linux with libseccomp.so.2, SciPy 1.17 and the setup in natural.md, supply local model files:

- [WSJ02Mix](https://huggingface.co/dellusional/sepformer-wsj02mix-int8-onnx) sepformer_int8.onnx as wsj.onnx
- [WHAMR](https://huggingface.co/codebucketsolutions/sepformer-whamr16k-onnx) sepformer.onnx as wham.onnx

The measured runs blocked network sockets before loading ONNX Runtime or Whisper. Keep all generated .npy files local. Timing includes resampling and selection, excludes model loading and ASR. CPU with two ONNX intra-op threads, entire utterance at once. RSS includes Python and test buffers. No Android device measurements.

```sh
export OPENBLAS_NUM_THREADS=1
python separate.py wsj
python separate.py wham
python separate.py asr wsj wham
```

Rows show model, clip, condition, chosen channel (zero-based), selected and best SI-SDR gains in dB, elapsed seconds and peak MiB. Recognition rows show model, clip, reference characters and edits. Last lines show SHA256 and total processing seconds per model in WSJ then WHAMR order.

```
wsj 0 crowd 1 3.809 3.809 10.01 493.8
wsj 0 quiet 1 -14.103 8.303 8.718 797.7
wsj 1 crowd 1 -1.542 -1.542 10.172 811.8
wsj 1 quiet 1 -10.66 4.805 10.821 825.7
wsj 2 crowd 1 2.655 2.655 11.553 852.4
wsj 2 quiet 1 -24.976 11.497 12.278 860.7
wsj 3 crowd 1 1.17 1.17 12.367 867.4
wsj 3 quiet 1 -11.028 4.517 9.918 874.3
wham 0 crowd 0 2.694 2.694 40.371 1418.0
wham 0 quiet 0 -9.671 6.853 49.89 2032.0
wham 1 crowd 0 -0.078 -0.078 49.586 2066.0
wham 1 quiet 0 -12.906 5.534 46.022 2100.9
wham 2 crowd 0 -0.502 -0.502 42.891 2124.0
wham 2 quiet 0 -30.993 10.089 53.745 2146.5
wham 3 crowd 0 -0.902 -0.902 49.516 2273.8
wham 3 quiet 1 -1.814 -1.814 47.624 2285.3
wsj 0 53 18
wham 0 53 12
wsj 1 89 37
wham 1 89 49
wsj 2 77 47
wham 2 77 55
wsj 3 71 56
wham 3 71 56
759a0326c99b6fc695bebb7ac9c8037c3d15d44ecf277c07d8d6edfb44db0084  wham.onnx
c28ef4168295b182fbf4b18b3c5743d649d39cbf7e0eee8b0e49a653f35bcb5e  wsj.onnx
85.837
379.645
```
