# Soumili AI

A fresh Android voice-assistant project. This repository contains the new Soumili AI codebase; no legacy Srija AI source is reused.

## Planned behavior
- ONNX keyword spotting only while asleep.
- Android SpeechRecognizer for Bengali commands during an active conversation.
- “Bye” returns to wake-word sleep mode.
- “Bye Soumili” fully stops microphone capture, recognizers, TTS and the foreground service.
- Android TextToSpeech with Bengali (Bangladesh) preferred and Bengali (India) fallback.
- No access to banking/payment apps; never read or handle OTPs, PINs, passwords or CVVs.

## Model assets
Large ONNX model binaries are not committed. Add the exact model files under `app/src/main/assets/kws/` after validating the matching KWS model and pronunciation encoding. The currently selected English/Chinese KWS model is not Bengali-trained, so detection of “Soumili” must be tested and is not guaranteed.

## Build target
Android 8.0+ (minSdk 26), with device testing on Android 15. Do not commit API keys, tokens, passwords or signing keys.
