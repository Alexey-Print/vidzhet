#!/usr/bin/env bash
set -euo pipefail
if [ "$1" != 34 ]; then exit 0; fi
adb shell am instrument -w -r -e showcase true ru.alexey.vidzhet.store.test/ru.alexey.vidzhet.CompatSmoke | tee showcase.txt
grep -q 'PASS: six real application screenshots' showcase.txt
grep -q 'INSTRUMENTATION_CODE: -1' showcase.txt
for f in 01-widget 02-widget 03-widget 04-birthdays 05-edit 06-card; do
  adb exec-out run-as ru.alexey.vidzhet.store cat "files/store-$f.png" > "store-$f.png"
  test -s "store-$f.png"
done
