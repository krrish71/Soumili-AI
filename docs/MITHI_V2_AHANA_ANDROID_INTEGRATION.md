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

## Existing Soumili Android app
- Java Android app, namespace/application ID `com.soumili.ai`
- minSdk 26, compileSdk 36, Android Gradle Plugin 9.3.1
- Existing speech output uses Android `TextToSpeech`.
- Existing optional NekoSpeak integration checks for package `com.nekospeak.tts` and voice ID `mithi:bn:charvi`. That is a separate Mithi Edge/v1 engine and must not be misrepresented as Mithi v2 Ahana.
- Keep Android Bengali TTS as fallback until the Ahana pipeline is actually validated.

## Recommended implementation sequence
1. Build a reproducible Linux/Colab CPU/GPU reference runner from the upstream model and confirm `--lang bn --voice ahana` audio output.
2. Validate the community ONNX graphs against the upstream Python output using identical Bengali text, voice and seed.
3. Implement and test the missing frontend and autoregressive orchestration on desktop first.
4. Export or package all runtime assets in a form supported by ONNX Runtime Mobile for Android ARM64; verify all operators and external tensor data load.
5. Add an Android TTS provider wrapper with background inference, cancellation, streaming/chunking, 24 kHz playback, model download/storage checks and system-TTS fallback.
6. Test entirely offline on the target Redmi Note 13 5G: cold start, latency, peak RAM, heat, battery, pronunciation, repeated requests and service interaction.
7. Only then make Ahana selectable/default and publish a build.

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
