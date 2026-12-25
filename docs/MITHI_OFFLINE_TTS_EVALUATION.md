# Mithi Offline Bengali TTS — Android Integration Evaluation

Status: `SoumiliVoiceService` now routes to the optional NekoSpeak Mithi Edge Android TTS engine when offline and the engine is installed with the Bengali Charvi voice available. When online, it prefers the device's network Bengali voice. Android system TTS remains the fallback. This bridge has not yet been built or device-tested.

## Why this is not a drop-in Android dependency

The upstream `Oomni/mithi-v1-edge` model card documents:
- Bengali (`bn`) support and five female voices: `charvi`, `ahana`, `vaidehi`, `malini`, `jahnavi`.
- Apache-2.0 license.
- 39 MB model weights and about 46 MB including tokenizer files.
- Python 3.10+ runtime with PyTorch >= 2.4 and additional text-normalization/phonemization dependencies.
- An `onnx/` directory specifically described as files for the browser demo.
- A stated limitation: intonation and emotion are flatter than natural human speech; compact model trades some naturalness for size.

Therefore, adding the Hugging Face model files or a guessed Gradle dependency would not make the current Java Android app speak with Mithi. Do not remove the working Android TextToSpeech fallback until a complete on-device inference path has been built and tested.

## Proposed integration path

1. Build a small proof-of-concept using the upstream browser ONNX implementation inside a local Android WebView, with all JS/WASM/model assets packaged or downloaded once into app-private storage.
2. Confirm that the full text-normalization, phonemization, tokenization, ONNX graph execution, and audio playback pipeline works with airplane mode enabled after the first asset download.
3. Test all five female voices with natural Bengali phrases, numbers, dates, English loanwords, and longer replies on a Redmi 15C-class device.
4. Measure cold-start time, synthesis latency, peak memory, APK/download size, and audio glitches.
5. A practical native Android integration was found in the open-source NekoSpeak project. Its Mithi Edge engine implements the model graphs, phoneme processing and Android TTS service. To avoid copying a large set of Kotlin, ONNX and native G2P modules into this Java app, this branch uses Android's public TextToSpeech engine API to connect to NekoSpeak when it is installed.
6. The current branch selects NekoSpeak's `mithi:bn:charvi` voice when the phone is offline and that voice is exposed by the installed NekoSpeak engine. When online, it prefers an installed network-required Bengali voice from the system TTS engine. If NekoSpeak or its Mithi Bengali voice is unavailable, it falls back to Android system TTS.
7. NekoSpeak must be installed separately; in NekoSpeak choose/download Mithi v1 Edge and select the female Charvi Bengali voice. The Soumili integration cannot download or configure NekoSpeak's model bank automatically.
7. Keep the TTS engine separate from speech recognition and the AI answer provider. This work changes voice output only; it does not make the language model offline.

## Acceptance criteria

- No paid API, API key, server inference, or per-request usage quota.
- Speech generation works offline after model/runtime assets are present locally.
- Bengali female voice can be selected by stable voice ID.
- Existing listen/speak sequencing, barge-in, stop, and service lifecycle remain intact.
- No regression to existing safety restrictions around financial apps, OTPs, PINs, passwords, and user-confirmed calls/messages.
- CI debug APK builds successfully and a device test is completed before merging.

## Upstream references

- Model: https://huggingface.co/Oomni/mithi-v1-edge
- Demo: https://huggingface.co/spaces/Oomni/mithi-v1-edge-demo
- License: Apache-2.0 (retain upstream license and acknowledgements when redistributing model/code).

This document records the NekoSpeak TextToSpeech bridge and verified upstream integration path. The bridge and APK still require a successful CI build and handset test before it can be called complete.
