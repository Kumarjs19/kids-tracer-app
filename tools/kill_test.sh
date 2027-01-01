#!/bin/sh
# Kills the app in the middle of saving, again and again, and checks each time that a new process finds one whole state.
# Needs one emulator or phone with the debug app and its test app installed: sh tools/kill_test.sh [times]
run() { adb shell am instrument -w -e class com.example.kidstracer.StorageOnPhoneTest#aKilledAppFindsOneWholeState -e role "$1" "$(adb shell pm list instrumentation | sed -n 's/^instrumentation:\(com\.example\.kidstracer[^ ]*\).*/\1/p' | head -1)"; }
i=0; while [ $i -lt "${1:-30}" ]; do
  i=$((i + 1))
  out=$(run write); case "$out" in *"Process crashed"*) ;; *) echo "round $i: the process was not killed: $out"; exit 1;; esac
  out=$(run check); case "$out" in *"OK (1 test)"*) ;; *) echo "round $i: $out"; exit 1;; esac
done
echo "$i kills, one whole state every time"
