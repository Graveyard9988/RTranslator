#!/bin/bash
set -euo pipefail
mkdir -p evidence
adb install "$(find apk -name '*.apk' -print -quit)"
adb install probe.apk
adb logcat -c
adb shell am start -W -n org.example.localecheck/.Probe
sleep 3
adb logcat -d -s LocaleProbe:I > evidence/resources.txt
cat evidence/resources.txt
pkg=nie.translator.rtranslator
adb shell cmd locale help || true
for tag in en-US fa-IR ar-EG ja-JP ko-KR zh-HK tr-TR; do
  adb shell am force-stop "$pkg"
  adb shell cmd locale set-app-locales "$pkg" --user 0 --locales "$tag"
  adb shell cmd locale get-app-locales "$pkg" --user 0
  adb shell am start -W -n "$pkg/.LoadingActivity"
  sleep 3
  adb shell uiautomator dump /sdcard/screen.xml
  adb pull /sdcard/screen.xml "evidence/$tag.xml"
  adb exec-out screencap -p > "evidence/$tag.png"
  python3 -c 'import sys,xml.etree.ElementTree as ET; nodes=list(ET.parse(sys.argv[1]).iter("node")); print(sys.argv[1],[(n.get("package"),n.get("text")[:55]) for n in nodes if n.get("text")][:6]);assert any(n.get("package")=="nie.translator.rtranslator" for n in nodes)' "evidence/$tag.xml"
done
adb logcat -b crash -d >evidence/crash.txt
! grep -q "Process: $pkg" evidence/crash.txt || exit 1
grep 'FINISHED failures=0$' evidence/resources.txt
grep -q 'توجه\|بعدی\|سیاست حفظ حریم خصوصی' evidence/fa-IR.xml
