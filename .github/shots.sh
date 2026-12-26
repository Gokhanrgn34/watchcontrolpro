#!/bin/bash
# Emülatörde her ekranı açıp görüntü alır. Kullanım: shots.sh <mobile|wear> "<ekranlar>"
mkdir -p shots
if [ "$1" = wear ]; then APK=out/WatchControlPro-saat.apk; ACT=.WatchActivity
else APK=out/WatchControlPro-telefon.apk; ACT=.MainActivity; fi
adb install -g "$APK" || exit 1
adb logcat -c
for s in $2; do
  adb shell am force-stop com.gokhan.watchcontrol
  adb shell am start -W -n com.gokhan.watchcontrol/$ACT --es screen $s
  sleep 6
  adb exec-out screencap -p > shots/$1-$s.png
done
if [ "$1" = mobile ]; then
  # koruma modu açılışı çökmeden çalışıyor mu
  adb shell am force-stop com.gokhan.watchcontrol
  adb shell am start -W -n com.gokhan.watchcontrol/$ACT --es screen guard
  sleep 3
  adb shell uiautomator dump /sdcard/u.xml
  XY=$(adb shell cat /sdcard/u.xml | python3 -c "import sys,re; m=re.search(r'text=\"Korumayı aç\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.read()); print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m else None")
  [ "$XY" != None ] && adb shell input tap $XY
  sleep 5
  adb exec-out screencap -p > shots/mobile-guard-on.png
  adb shell dumpsys activity services com.gokhan.watchcontrol | grep -E "ServiceRecord|isForeground" > shots/service.txt
fi
adb logcat -d -s AndroidRuntime:E > shots/$1-crash.txt
