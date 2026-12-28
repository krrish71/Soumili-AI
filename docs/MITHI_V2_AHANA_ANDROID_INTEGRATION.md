# Mithi v2 Flash — Ahana Android integration status

Status: **research spike only**. Ahana is the user's selected voice. It is not yet integrated into the app, and no APK containing Ahana has been built or tested.

## Selected upstream model
- Model: https://huggingface.co/Oomni/mithi-v2-flash
- Voice ID: `ahana`
- Language code: `bn`
- Output: 24 kHz mono
- Original checkpoint: 99.1M parameters, approximately 199 MB, BF16 Safetensors
- License: Apache-2.0 (retain upstream license and acknowledgements)

The upstream model card lists five female voices, including Ahana, and Bengali among 11 supported languages. It also warns that prosody is less expressive than natural human speech, rare names/loanwords can be mispronounced, and no human MOS evaluation is published.

## Important discovery: community ONNX export exists
A community conversion is available at:
https://huggingface.co/AXEUS6354/mithi-v2-flash-onnx

It is an FP32 ONNX conversion, approximately 392 MB, licensed Apache-2.0. The model card documents five graphs:
- `indic_encoder.onnx`
- `writer_read.onnx`
- `writer_step.onnx`
- `kokoro_text.onnx`
- `kokoro_decode.onnx`

**This is not a ready-to-call Android TTS model.** The ONNX model card explicitly says:
- Every ONNX graph needs its sibling `.onnx.data` external weights file.
- Text normalisation, espeak-ng grapheme-to-phoneme (G2P), and SentencePiece frontend are not included in the graphs.
- The prosody writer is autoregressive: the host application must call `writer_step` once per phoneme token.
- The host must apply the 13 prosody heads and align the Kokoro text encoder output using predicted durations before decoding.
- Voice/language IDs and speaker conditioning must match the upstream config.

Therefore merely adding ONNX Runtime and selecting an `ahana` string will not generate speech. The app needs the complete preprocessing/tokenization/orchestration/audio pipeline, plus model files and correct voice conditioning.

## Android implementation found and selected
A maintained Android TTS engine, [NekoSpeak](https://github.com/siva-sub/NekoSpeak), contains a native Kotlin/ONNX Runtime pipeline for `mithi_flash`, including the five ONNX graphs, BF16 prosody heads, length-conditioned voice style extraction, phonemizer integration, and the 10-speaker voice catalog. Its current catalog includes the exact voice ID `mithi:bn:ahana`. The implementation is an Android `TextToSpeechService`, so Soumili can use it through the standard Android TTS API instead of embedding a second copy of the full inference stack.

**Integration approach in this branch:** Soumili now prefers the installed NekoSpeak TTS engine and requests the exact `mithi:bn:ahana` voice. If that engine or voice is unavailable, Soumili falls back to the phone's Bengali system TTS. NekoSpeak must be installed separately, and its **Mithi v2 Flash** model must be downloaded and selected in NekoSpeak before Ahana can synthesize. The upstream ONNX conversion is community-produced, not an official Oomni export. Its model bank is roughly 440 MB installed; allow additional temporary storage during installation.

This is an integration through NekoSpeak's Android TTS service, not a model bundled inside the Soumili APK. Ordinary Ahana synthesis is local/offline after the model is installed.

## Existing Soumili Android app
- Java Android app, namespace/application ID `com.soumili.ai`
- minSdk 26, compileSdk 36, Android Gradle Plugin 9.3.1
- Existing speech output uses Android `TextToSpeech`.
- Existing optional NekoSpeak integration checks for package `com.nekospeak.tts` and now requests `mithi:bn:ahana`.
- The Soumili code change does not itself install NekoSpeak or download the Mithi v2 model. Both must be present/configured on the handset.
- Keep Android Bengali TTS as fallback until Ahana is available from the external engine.

## Remaining validation and release sequence
1. Install NekoSpeak on the target handset and download/select **Mithi v2 Flash** in its model manager.
2. Confirm that Android exposes `mithi:bn:ahana` through the NekoSpeak TTS engine and that Soumili selects it while offline.
3. Test Bengali samples, cancellation, repeated utterances, cold-start latency, peak RAM, heat, battery, and service interaction on the Redmi Note 13 5G.
4. Verify fallback behavior with NekoSpeak absent, model absent, and voice unavailable.
5. Build and install the Soumili APK from this branch; no successful build or device test is claimed yet.

## Non-negotiable behavior
- No paid API and no cloud inference for ordinary speech synthesis.
- One-time model/runtime download is allowed; synthesis must work offline afterwards.
- Do not transmit user text or voice to an external service.
- Keep speech recognition and AI-answer provider independent from TTS.
- Never select the v1 Charvi voice and label it Ahana.

## Source references
- Original model card: https://huggingface.co/Oomni/mithi-v2-flash
- Original model config: https://huggingface.co/Oomni/mithi-v2-flash/blob/main/config.json
- Community ONNX export and graph contract: https://huggingface.co/AXEUS6354/mithi-v2-flash-onnx
- Chaquopy Android integration documentation (potential Python embedding route; does not by itself guarantee PyTorch/model dependency compatibility): https://chaquo.com/chaquopy/doc/current/android.html


## Source implementation inspected
- NekoSpeak Mithi engine: https://github.com/siva-sub/NekoSpeak/blob/758a327e60f99e5849eeaf5910432c73e964a1fc/engines/src/main/java/com/nekospeak/tts/engine/mithi/MithiEngine.kt
- NekoSpeak Flash conditioning: https://github.com/siva-sub/NekoSpeak/blob/758a327e60f99e5849eeaf5910432c73e964a1fc/engines/src/main/java/com/nekospeak/tts/engine/mithi/FlashConditioning.kt
- NekoSpeak voice catalog: https://github.com/siva-sub/NekoSpeak/blob/758a327e60f99e5849eeaf5910432c73e964a1fc/data/src/main/java/com/nekospeak/tts/data/VoiceDefinitions.kt
