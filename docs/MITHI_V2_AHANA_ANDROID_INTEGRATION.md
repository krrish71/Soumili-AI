# Mithi v2 Flash — Ahana voice integration for Soumili AI

Status: selected by the user on 2026-12-25. **Not yet integrated into the Android app and no APK has been built with Ahana.**

## Selected voice
- Repository: https://huggingface.co/Oomni/mithi-v2-flash
- Language: Bengali (`bn`)
- Voice ID: `ahana`
- Output: 24 kHz mono audio
- Weights: approximately 199 MB, BF16 Safetensors
- License: Apache-2.0; retain the upstream license and acknowledgements when redistributing.

## Verified upstream runtime
The upstream model card documents Python 3.10+, PyTorch >= 2.4, Transformers >= 5, Safetensors, SentencePiece, NumPy, SoundFile, Misaki, espeak-ng/phonemizer and spaCy dependencies. The documented CPU command is:

```bash
python run.py --device cpu --threads 4 --lang bn --voice ahana --text "বাবা, তুমি কেমন আছো?" --out ahana.wav
```

The model card states CPU inference is supported, but its published speed measurement is on an AMD EPYC 9554 server CPU, not an Android handset. BF16 checkpoint weights are not a ready-to-use Android ONNX/TFLite package. The model repository provides a Python runtime; it does not document a native Android SDK or Android-ready ONNX export for v2 Flash.

## Current Soumili architecture
Soumili is a Java Android app using Android's public TextToSpeech API. The current feature branch's optional NekoSpeak bridge is for the separately installed NekoSpeak Mithi Edge engine and currently selects `mithi:bn:charvi`. That v1 Edge bridge cannot be relabelled as Mithi v2 Ahana. Do not silently substitute Charvi or claim Ahana is active.

## Implementation decision
Do not change the current TTS selection to `mithi:bn:ahana` unless the installed engine actually exposes that exact voice and the selected model version is confirmed. The existence of an Android TTS engine package is not proof that it contains Mithi v2 Flash.

A valid Android integration needs one of these verified routes:
1. A maintained Android runtime/export for Mithi v2 Flash (including the text normalizer, Bengali phonemizer/tokenizer, all model components and voice conditioning), or
2. A tested on-device Python/PyTorch Android runtime capable of running the complete upstream pipeline on the target Redmi Note 13 5G.

Before enabling Ahana by default:
- Verify that the entire inference pipeline runs offline after a one-time model/runtime download.
- Test Bengali text, numbers, names, punctuation and mixed Bengali-English.
- Measure cold start, synthesis latency, peak RAM, battery/thermal behavior and playback stability on the target phone.
- Keep Android system Bengali TTS as fallback if the model fails or is unavailable.
- Do not upload user speech/text to a server; no cloud inference or paid API is required by the intended design.
- Keep voice generation separate from speech recognition and the AI answer provider.

## Important model limitations
The upstream model card notes flatter intonation/emotion than natural human speech, possible mispronunciation of rare names and loanwords, and no published MOS/human listening evaluation. CPU support on desktop/server does not establish acceptable speed or compatibility on Android.

## Sources
- Model card: https://huggingface.co/Oomni/mithi-v2-flash
- Upstream runtime: https://huggingface.co/Oomni/mithi-v2-flash/blob/main/run.py
- Model config: https://huggingface.co/Oomni/mithi-v2-flash/blob/main/config.json
- Existing NekoSpeak Android TTS engine: https://github.com/siva-sub/NekoSpeak
