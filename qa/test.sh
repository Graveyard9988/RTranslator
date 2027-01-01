#!/bin/bash
set -euo pipefail
mkdir -p evidence
adb install "$(find apk -name '*.apk' -print -quit)"
adb install probe.apk
adb logcat -c
adb shell pm grant org.example.localecheck android.permission.RECORD_AUDIO
adb shell settings put secure tts_default_synth org.example.localecheck
adb shell settings get secure tts_default_synth
adb shell cmd package query-services -a android.intent.action.TTS_SERVICE
adb shell am start -W -n org.example.localecheck/.Audio
for n in {1..70}; do
  adb logcat -d -s VoiceCheck:I AndroidRuntime:E TextToSpeech:V TextToSpeechService:V TtsEngines:V TextToSpeechManagerService:V > evidence/audio.txt
  if grep -Eq 'PASS|FAILED|FATAL EXCEPTION' evidence/audio.txt; then break; fi
  sleep 1
done
cat evidence/audio.txt
grep -q 'VoiceCheck: PASS' evidence/audio.txt
