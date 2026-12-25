# Soumili AI

Android voice assistant using the phone's built-in speech services.

## Voice
- Speech recognition: Android `SpeechRecognizer`, requesting Bengali (Bangladesh, `bn-BD`). The phone's configured recognition service (normally Google Speech Services when selected) handles recognition.
- Speech output: Android `TextToSpeech`, using the installed system TTS engine.
- Voice preference: Bengali (India, `bn-IN`) first; Bengali (Bangladesh, `bn-BD`) if India Bengali is unavailable.
- No Mithi, ONNX, Goruut, NekoSpeak, external TTS app, or downloaded speech model is required.
- The voice foreground service supports the Soumili wake word and command flow.

## Other capabilities
- Launch shortcuts for YouTube, Facebook, WhatsApp and Messenger.
- Contact picker and phone dialer handoff.
- Message sharing requires the user to review and send in the target app.
- Accessibility service is a restricted scaffold, not general-purpose device control.

## Security
- Banking and mobile financial service automation is unsupported.
- OTPs, PINs, passwords, CVVs and banking screens must not be read, captured, stored or transmitted.
- Outgoing calls, messages and posts require the user's confirmation.

## Build
Android 8.0+ (minSdk 26). The GitHub Actions workflow builds the app. Do not commit API keys, tokens, passwords or signing keys.
