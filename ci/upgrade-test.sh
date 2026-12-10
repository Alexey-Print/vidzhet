#!/bin/bash
# Проверка: данные, созданные в опубликованной 1.42, сохраняются после обновления на 1.49.
# Аргументы: старый APK, новый APK, папка для результатов, ожидаемый versionCode нового (по умолчанию 49).
set -euo pipefail
OLD="$1"; NEW="$2"; OUT="$3"; VER="${4:-49}"
PKG=ru.alexey.vidzhet
D=/data/data/$PKG
mkdir -p "$OUT"
sh_() { adb shell "$@" | tr -d '\r'; }

adb root; sleep 5; adb wait-for-device
adb install "$OLD"
sh_ dumpsys package $PKG | grep versionCode | tee "$OUT/old-version.txt"
adb shell am start -W -n $PKG/.SettingsActivity; sleep 3
adb shell am force-stop $PKG

APPUID=$(sh_ stat -c %u $D)
adb push ci/upgrade-data/nastroiki.xml ci/upgrade-data/bdays.xml ci/upgrade-data/photo.jpg /data/local/tmp/
adb shell mkdir -p $D/shared_prefs $D/files/photos
adb shell cp /data/local/tmp/nastroiki.xml /data/local/tmp/bdays.xml $D/shared_prefs/
adb shell cp /data/local/tmp/photo.jpg $D/files/photos/1700000000001.jpg
adb shell chown -R $APPUID:$APPUID $D/shared_prefs $D/files
adb shell chmod 660 $D/shared_prefs/nastroiki.xml $D/shared_prefs/bdays.xml $D/files/photos/1700000000001.jpg
adb shell restorecon -R $D

# Старая версия открывает и использует эти данные
adb shell am start -W -n $PKG/.SettingsActivity; sleep 3
adb exec-out screencap -p > "$OUT/old-settings.png"
adb shell am start -W -n $PKG/.BirthdaysActivity; sleep 3
adb exec-out screencap -p > "$OUT/old-birthdays.png"
adb shell am force-stop $PKG
sh_ cat $D/shared_prefs/bdays.xml > "$OUT/before-bdays.xml"
sh_ cat $D/shared_prefs/nastroiki.xml > "$OUT/before-nastroiki.xml"
sh_ sha256sum $D/files/photos/1700000000001.jpg | cut -d' ' -f1 > "$OUT/before-photo.txt"

# Обновление поверх, без удаления
adb logcat -c
adb install -r "$NEW"
sh_ dumpsys package $PKG | grep versionCode | tee "$OUT/new-version.txt"
grep -q "versionCode=$VER " "$OUT/new-version.txt"

# Сразу после обновления файлы данных те же
sh_ cat $D/shared_prefs/bdays.xml > "$OUT/after-install-bdays.xml"
cmp "$OUT/before-bdays.xml" "$OUT/after-install-bdays.xml"

# Новая версия открывает данные
adb shell am start -W -n $PKG/.SettingsActivity; sleep 3
adb exec-out screencap -p > "$OUT/new-settings.png"
adb shell am start -W -n $PKG/.BirthdaysActivity; sleep 3
adb exec-out screencap -p > "$OUT/new-birthdays.png"
adb shell am force-stop $PKG
sh_ cat $D/shared_prefs/bdays.xml > "$OUT/after-bdays.xml"
sh_ cat $D/shared_prefs/nastroiki.xml > "$OUT/after-nastroiki.xml"
sh_ sha256sum $D/files/photos/1700000000001.jpg | cut -d' ' -f1 > "$OUT/after-photo.txt"
adb logcat -d -s AndroidRuntime:E > "$OUT/errors.txt" || true

cmp "$OUT/before-bdays.xml" "$OUT/after-bdays.xml"
cmp "$OUT/before-photo.txt" "$OUT/after-photo.txt"
for n in 'Тест Мама' 'Тест Друг' 'Тест Сестра'; do grep -q "$n" "$OUT/after-bdays.xml"; done
for kv in 'name="time" value="2"' 'name="today" value="6"' 'name="alpha" value="60"' 'name="widgetMode" value="1"' 'name="birthdayBgOpacity" value="40"' 'name="showSec" value="false"'; do
  grep -Fq "$kv" "$OUT/after-nastroiki.xml" || { echo "LOST: $kv"; exit 1; }
done
if grep -q 'FATAL' "$OUT/errors.txt"; then echo "CRASH"; cat "$OUT/errors.txt"; exit 1; fi
echo "PASS: data kept after update to $VER" | tee "$OUT/result.txt"
