#!/bin/bash
set -euo pipefail
cd "$(dirname "$0")/.."
export ANDROID_HOME="$PWD/.local/sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_USER_HOME="$PWD/.local/android-user"
export ANDROID_EMULATOR_HOME="$ANDROID_USER_HOME"
export ANDROID_AVD_HOME="$ANDROID_USER_HOME/avd"
export PATH="$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"
name=LuzTablet
port=5584
serial=emulator-$port
avd="$ANDROID_AVD_HOME/$name.avd"
image=system-images/android-30/google_apis_playstore/arm64-v8a
log="$PWD/.local/emulator.log"
if [[ ! -x "$ANDROID_HOME/emulator/emulator" || ! -f "$ANDROID_HOME/$image/system.img" ]]; then
    echo "Local emulator missing. See docs/development.md."
    exit 1
fi
if [[ ! -f build/Luz.apk ]]; then scripts/build.sh; fi
mkdir -p "$avd"
printf 'avd.ini.encoding=UTF-8\npath=%s\ntarget=android-30\n' "$avd" > "$ANDROID_AVD_HOME/$name.ini"
if [[ ! -s "$avd/config.ini" ]]; then
cat > "$avd/config.ini" <<CONFIG
AvdId=$name
avd.ini.displayname=Luz Tablet
avd.ini.encoding=UTF-8
abi.type=arm64-v8a
hw.cpu.arch=arm64
hw.cpu.ncore=4
hw.device.name=Generic Tablet
hw.device.manufacturer=Generic
hw.keyboard=yes
hw.audioInput=yes
hw.audioOutput=yes
hw.mainKeys=no
hw.gpu.enabled=yes
hw.gpu.mode=auto
hw.initialOrientation=portrait
hw.lcd.width=1080
hw.lcd.height=1620
hw.lcd.density=260
hw.ramSize=2560
hw.camera.back=none
hw.camera.front=none
hw.dPad=no
hw.trackBall=no
hw.battery=yes
disk.dataPartition.size=4G
vm.heapSize=256
showDeviceFrame=no
skin.dynamic=yes
skin.name=1080x1620
skin.path=1080x1620
image.sysdir.1=$image/
tag.id=google_apis_playstore
tag.display=Google Play
PlayStore.enabled=true
CONFIG
fi
tablet() { adb -s "$serial" "$@"; }
adb start-server
if ! adb devices | grep -q "^$serial[[:space:]]"; then
    echo "Starting the Luz tablet…"
    nohup emulator -avd "$name" -port "$port" -no-boot-anim -gpu swiftshader_indirect -no-snapshot -no-metrics -timezone America/Santo_Domingo >"$log" 2>&1 </dev/null &
    pid=$!
fi
for ((i=0; i<150; i++)); do
    if [[ -n "${pid:-}" ]] && ! kill -0 "$pid" 2>/dev/null; then
        tail -30 "$log"
        exit 1
    fi
    if [[ "$(tablet shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" == 1 ]]; then break; fi
    sleep 2
done
if [[ "$(tablet emu avd name | head -1 | tr -d '\r')" != "$name" ]]; then
    echo "LuzTablet was not found on $serial."
    exit 1
fi
echo "Installing the APK…"
tablet shell input keyevent KEYCODE_WAKEUP
tablet shell wm dismiss-keyguard
tablet install --no-incremental -r build/Luz.apk
tablet shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n doapp.luz/.Home
echo "Luz is running. Keep this window open until you close the emulator."
if [[ -n "${pid:-}" ]]; then wait "$pid"; fi
