# Ablation Study

Fresh validation on 49 images. Same reader and shared model load. Times include scoring.

| Mode | CER | WER | Seconds | Review |
|---|---:|---:|---:|---:|
| padded | 24.46% | 81.42% | 16.84 | 36 |
| balanced | 12.70% | 40.46% | 31.29 | 47 |
| word_vote | 10.53% | 34.22% | 49.50 | 47 |

Additional views and voting improve aggregate accuracy at higher cost. Keep the existing selection. Test labels never enter recognition. Background, skew and column changes need separate controlled validation.

## Additional validation runs

Change only the horizontal scales for disputed crops in Reader.read. Repeat the validation benchmark for each set. The last setting reduced both rates slightly compared to word_vote but took longer. Retain it as an experimental desktop option. These differences are too small to establish an improvement across writers.

| Scales | CER | WER | Seconds |
|---|---:|---:|---:|
| 1.10, 1.23, 1.36 | 10.76% | 34.99% | 57.6 |
| 1.20, 1.40, 1.55 | 10.47% | 34.61% | 55.59 |
| 1.12, 1.25, 1.36, 1.48 | 10.49% | 33.97% | 65.06 |
