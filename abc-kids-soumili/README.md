# Soumili Kids — বাংলা ও English শেখার Voice App

A standalone Android learning app inspired by alphabet tracing and phonics apps.

## Features
- English A–Z with example words.
- Bengali vowels and consonants (স্বরবর্ণ ও ব্যঞ্জনবর্ণ).
- Tap any letter to hear Soumili speak it.
- Bengali and US English text-to-speech locale selection (device voices permitting).
- Optional voice input through Android Speech Recognizer.
- Simple, child-friendly letter cards.
- No API key, account, ads SDK or large model download.

## Build APK
Open this folder as an independent Android project in Android Studio, or run:
`gradle assembleDebug`

The APK output is:
`app/build/outputs/apk/debug/app-debug.apk`

GitHub Actions builds the APK automatically on changes to this folder. See the Actions tab and download the **Soumili-Kids-debug-apk** artifact.

## Voice notes
Speech output uses the Android device's installed Text-to-Speech engine and available Bengali/English voices. Voice input uses the device's installed speech recognition service and may require internet depending on the provider and language pack.

## Compatibility
Android 6.0+ (API 23), Java 17, Android Gradle Plugin 8.7.3.
