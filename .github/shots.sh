#!/bin/bash
# Emülatörde her ekranı açıp görüntü alır. Kullanım: shots.sh <mobile|wear> "<ekranlar>"
mkdir -p shots
if [ "$1" = wear ]; then APK=out/WatchControlPro-saat.apk; ACT=.WatchActivity
else APK=out/WatchControlPro-telefon.apk; ACT=.MainActivity; fi
adb install -g "$APK" || exit 1
adb logcat -c
if [ "$1" = wear ]; then sleep 90; fi
for s in $2; do
  adb shell am force-stop com.gokhan.watchcontrol
  adb shell am start -W -n com.gokhan.watchcontrol/$ACT --es screen $s
  sleep 6
  adb exec-out screencap -p > shots/$1-$s.png
done
if [ "$1" = wear ]; then
  tap() { # metni görünene kadar kaydır ve dokun
    for i in 1 2 3 4 5 6 7 8; do
      adb shell uiautomator dump /sdcard/u.xml >/dev/null
      XY=$(adb shell cat /sdcard/u.xml | python3 -c "import sys,re; m=re.search(r'text=\"[^\"]*$1[^\"]*\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"',sys.stdin.read()); print((int(m[1])+int(m[3]))//2,(int(m[2])+int(m[4]))//2) if m and int(m[4])-int(m[2])>20 else print('NO')")
      if [ "$XY" != NO ]; then adb shell input tap $XY; sleep 2; echo "OK $1" >> shots/taps.txt; return; fi
      adb shell input swipe 227 330 227 160 400; sleep 1
    done
    echo "BULUNAMADI $1" >> shots/taps.txt
  }
  shot() { sleep 1; adb exec-out screencap -p > shots/wear-$1.png; }
  back() { adb shell input swipe 60 227 400 227 200; sleep 2; }
  adb shell am force-stop com.gokhan.watchcontrol
  adb shell am start -W -n com.gokhan.watchcontrol/$ACT; sleep 5
  tap "Güvenlik"; shot t1-guard
  tap "Arka foto"; shot t2-reply
  tap "Tamam"; back; shot t3-back
  tap "Telefon kontrol"; shot t4-phone
  back; tap "IR kumanda"; shot t5-ir
  adb shell input keyevent KEYCODE_BACK; sleep 2; shot t6-keyback
fi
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
  # uzaktan komutları sına (emülatör kamerası/mikrofonu)
  adb root; sleep 5
  for c in photo_back:8 photo_front:8 video:28 audio:36; do
    adb shell am start-foreground-service -n com.gokhan.watchcontrol/.GuardService --es cmd ${c%:*}
    sleep ${c#*:}
  done
  adb shell cat /data/data/com.gokhan.watchcontrol/shared_prefs/wcp.xml > shots/prefs.txt
  adb shell ls -lR /sdcard/Pictures/WatchControlPro /sdcard/Movies/WatchControlPro /sdcard/Music/WatchControlPro > shots/files.txt 2>&1
fi
adb logcat -d -s AndroidRuntime:E > shots/$1-crash.txt
