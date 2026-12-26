# Hardware bench

A computer with two nodes on USB, which runs the tests of the real firmware every night (S14-T09). It finds what the firmware without a radio cannot show: the time on the air, the restarts of a real node and the limits of its memory.

**State:** the workflow and the script are ready, and nobody has run them with real nodes yet. They wait for the candidate to v1.0.

## What it needs

- A computer that is always on, with Linux, `socat` and the Android SDK (`ANDROID_HOME`).
- Two nodes that nobody uses for anything else. The tests erase their settings, their channels and their keys.
- **Their antennas**, and at least one metre between them. A strong signal this close can damage the receiver, so use the lowest power that they accept.

## Prepare it

1. Look at the names of the nodes with `ls -l /dev/serial/by-id/`. These names stay the same after a restart. Add your user to the group `dialout`.
2. Try it by hand, from the folder of the repository:

    ```bash
    export PAWTRACE_BENCH_GATEWAY=/dev/serial/by-id/usb-...
    export PAWTRACE_BENCH_COLLAR=/dev/serial/by-id/usb-...
    .github/hardware-bench.sh
    ```

3. In GitHub, **Settings, Actions, Runners, New self-hosted runner**, with the label `pawtrace-bench`. Run it with a user of its own, without administrator rights.
4. In **Settings, Secrets and variables, Actions, Variables**, add `BENCH_GATEWAY` and `BENCH_COLLAR` with the two names, and `HARDWARE_BENCH` with `true`.
5. Start the workflow **Hardware bench** by hand the first time.

> [!WARNING]
> The repository is public. The workflow runs only at its time or when somebody with permission starts it, and never for a pull request. Do not change that: a stranger could run a program in your computer. In **Settings, Actions, General**, leave the approval for the workflows of everybody from outside turned on.
