#!/usr/bin/env bash
# Starts an emulator on a GitHub machine and installs app-debug.apk from the folder it is run in.
set -e
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules
sudo udevadm control --reload-rules && sudo udevadm trigger --name-match=kvm
pip install --quiet pillow
S="$ANDROID_HOME/cmdline-tools/latest/bin"; I="system-images;android-35;google_apis;x86_64"
(yes || true) | "$S/sdkmanager" emulator platform-tools "$I" > /dev/null
export ANDROID_AVD_HOME="$HOME/.android/avd"; mkdir -p "$ANDROID_AVD_HOME"    # the two tools look in different places otherwise
echo no | "$S/avdmanager" create avd -n phone -k "$I" -d pixel_6
echo "$ANDROID_HOME/platform-tools" >> "$GITHUB_PATH"
nohup "$ANDROID_HOME/emulator/emulator" -avd phone -no-window -no-audio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 4096 > emulator.log 2>&1 &
sleep 5; kill -0 $! || { cat emulator.log; exit 1; }
A="$ANDROID_HOME/platform-tools/adb"
timeout 600 bash -c "until [ \"\$($A shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')\" = 1 ]; do sleep 3; done" || { tail -30 emulator.log; exit 1; }
for s in window_animation_scale transition_animation_scale animator_duration_scale; do $A shell settings put global $s 0; done
$A shell settings put secure show_ime_with_hard_keyboard 0
$A install -g app-debug.apk
