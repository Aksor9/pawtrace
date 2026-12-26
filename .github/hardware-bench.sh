#!/usr/bin/env bash
# Runs the tests of the real firmware against two nodes on USB: see docs/testing/hardware-bench.md.
# The nodes speak the same on USB as on the network, so socat makes each one look like a node of the network.
set -euo pipefail

gateway=${PAWTRACE_BENCH_GATEWAY:?the serial port of the gateway, for example /dev/serial/by-id/usb-...}
collar=${PAWTRACE_BENCH_COLLAR:?the serial port of the collar}

bridges=()
trap 'kill "${bridges[@]}" 2>/dev/null || true' EXIT

bridge() {
  local port=$1 device=$2
  [[ -e $device ]] || { echo "There is no $device" >&2; exit 1; }
  # A node that restarts takes its port away for some seconds, and then the bridge starts again.
  while true; do
    socat "TCP-LISTEN:$port,bind=127.0.0.1,reuseaddr" "FILE:$device,b115200,raw,echo=0,nonblock" 2>/dev/null || true
    sleep 1
  done &
  bridges+=($!)
}

bridge 4413 "$gateway"
bridge 4414 "$collar"
sleep 2

./gradlew :core:mesh:testDebugUnitTest --tests 'org.pawtrace.core.mesh.firmware.*' --rerun \
  -Ppawtrace.firmwareNode=127.0.0.1:4413 -Ppawtrace.firmwareCollar=127.0.0.1:4414
