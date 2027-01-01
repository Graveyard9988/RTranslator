# Short reference selection check

From qa/ on Linux use the network restriction in offline.py. Run OPENBLAS_NUM_THREADS=1 python voice_match.py --holdout with the same WSJ separator as separate.md, kaldi-native-fbank 1.24, PyArrow 25, ONNX Runtime 1.32 and FFmpeg. Supply the train parquet from [Persian Common Voice subset](https://huggingface.co/datasets/Pooya-Fallah/filtered_common_voice_fa_10_speakers) as sample.parquet and the sherpa-onnx speaker recognition release 3dspeaker_speech_campplus_sv_zh-cn_16k-common.onnx as embed.onnx. The script keeps extracted samples and embeddings in memory. No real-world identities are inferred.

A three-second reference from a different sentence matched 10/10 clean recordings by anonymous client label. On the first ten mixes the mixture correlation baseline missed the quieter target every time. The highest reference similarity matched the target channel in 9/10. An initial gate (0.4 score, 0.1 margin) falsely accepted 4/80 absent references. This motivated a stricter paired gate.

With different utterances and pairings of the same ten labels, the stricter gate declined all ten mixtures. The original single gate still falsely accepted one absent reference out of 80. These are repeated comparisons, not independent speaker trials. A skipped decision provides no translation benefit. Keep this out of production.

Rows contain trial, quieter and louder reference channels from clean audio correlation, mixture choice, reference choice, two single gated choices (-1 for abstention), absent matches, paired outcome, false pair count, seconds and peak MiB.

```
clean_top1 10 embedding_seconds 2.035363464999989
0 0 1 1 0 -1 -1 0 skip 0 2.892 633.3
1 1 0 0 1 1 -1 0 skip 0 2.943 728.0
2 1 0 0 1 -1 -1 0 skip 0 3.365 728.0
3 1 0 0 1 1 0 0 skip 0 3.175 728.0
4 0 1 1 0 -1 -1 0 skip 0 2.238 728.0
5 1 0 0 1 -1 0 0 skip 0 2.242 728.0
6 0 1 1 0 0 -1 0 skip 0 2.866 728.0
7 1 0 0 1 1 -1 0 skip 0 2.583 728.0
8 0 1 1 0 -1 1 1 skip 0 2.393 728.0
9 0 1 1 0 -1 -1 0 skip 0 2.424 728.0
41b4fad4818ee2233d9af435fd7d1866637e69d89fa77a01153ada25fb9ec58e  sample.parquet
e6af4d4c444f3dab01d991bb9b7d5af98eb979e329f6c8880a19d5553561ed25  embed.onnx
```
