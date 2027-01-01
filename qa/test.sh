#!/bin/bash
set -euo pipefail
mkdir -p evidence
adb install "$(find apk -name '*.apk' -print -quit)"
adb install probe.apk
adb shell pm grant org.example.localecheck android.permission.RECORD_AUDIO
adb logcat -c
adb shell am start -W -n org.example.localecheck/.Audio
for n in {1..70}; do
  adb logcat -d -s VoiceCheck:I Recorder:E processVoice:E AndroidRuntime:E TextToSpeech:V TextToSpeechService:V TtsEngines:V TextToSpeechManagerService:V > evidence/translation.txt
  if grep -Eq 'PASS|FAILED|FATAL EXCEPTION' evidence/translation.txt; then break; fi
  sleep 1
done
cat evidence/translation.txt
grep -q 'VoiceCheck: PASS' evidence/translation.txt

python3 qa/handoff.py
