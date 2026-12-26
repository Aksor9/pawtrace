#!/usr/bin/env bash
# Starts an emulator without a window, for the tests that need a phone. Usage: start-emulator.sh <API level>
# It uses the tools that the runners of GitHub have, so no action of somebody else touches the build.
set -euo pipefail

image="system-images;android-$1;aosp_atd;x86_64"
tools="$ANDROID_HOME/cmdline-tools/latest/bin"

# Without it, the emulator has to imitate the processor and takes hours.
echo 'KERNEL=="kvm", GROUP="kvm", MODE="0666", OPTIONS+="static_node=kvm"' | sudo tee /etc/udev/rules.d/99-kvm.rules
sudo udevadm control --reload-rules
sudo udevadm trigger --name-match=kvm

# The tool that makes the phone and the one that starts it look in different folders if nobody tells them.
export ANDROID_AVD_HOME="$HOME/.android/avd"
mkdir -p "$ANDROID_AVD_HOME"

"$tools/sdkmanager" --install "$image" "emulator" "platform-tools" > /dev/null
echo no | "$tools/avdmanager" create avd --force --name phone --package "$image" --device pixel_6

# With "swiftshader_indirect", MapLibre fails with std::bad_alloc and draws no icons nor letters.
nohup "$ANDROID_HOME/emulator/emulator" -avd phone -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swangle_indirect -memory 4096 > "$RUNNER_TEMP/emulator.log" 2>&1 &

adb="$ANDROID_HOME/platform-tools/adb"
timeout 300 "$adb" wait-for-device
timeout 300 "$adb" shell 'while [ "$(getprop sys.boot_completed)" != 1 ]; do sleep 1; done'
for scale in window_animation_scale transition_animation_scale animator_duration_scale; do
  "$adb" shell settings put global "$scale" 0
done
