#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
AVD_NAME="atlas-visual-review"
AVD_SERIAL="emulator-5554"
API_LEVEL="35"
OUTPUT_DIR="${ANDROID_VISUAL_REVIEW_DIR:-${RUNNER_TEMP:-/tmp}/atlas-android-visual-review}"
AVD_HOME="${ANDROID_AVD_HOME:-${HOME}/.android/avd}"
EMULATOR_LOG="$OUTPUT_DIR/emulator.log"
CAPTURE_LOG="$OUTPUT_DIR/visual-review-runner.log"
EMULATOR_PID=""

: "${ANDROID_HOME:=${ANDROID_SDK_ROOT:-/usr/local/lib/android/sdk}}"
export ANDROID_HOME
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_AVD_HOME="$AVD_HOME"

# GitHub's Ubuntu image ships the SDK, but its command-line tools may be under
# either `latest` or a versioned directory depending on the image revision.
SDKMANAGER_DIR=""
for candidate in \
    "$ANDROID_HOME/cmdline-tools/latest/bin" \
    "$ANDROID_HOME/cmdline-tools/16.0/bin" \
    "$ANDROID_HOME/cmdline-tools/15.0/bin" \
    "$ANDROID_HOME/tools/bin"; do
    if [[ -x "$candidate/sdkmanager" && -x "$candidate/avdmanager" ]]; then
        SDKMANAGER_DIR="$candidate"
        break
    fi
done
if [[ -z "$SDKMANAGER_DIR" ]]; then
    echo "Android SDK command-line tools were not found under $ANDROID_HOME" >&2
    find "$ANDROID_HOME" -maxdepth 4 -type f \( -name sdkmanager -o -name avdmanager \) -print 2>/dev/null | head -n 40 >&2 || true
    exit 1
fi
export PATH="$SDKMANAGER_DIR:$ANDROID_HOME/platform-tools:$ANDROID_HOME/emulator:$PATH"

mkdir -p "$OUTPUT_DIR" "$AVD_HOME"
rm -f "$OUTPUT_DIR"/*.png "$OUTPUT_DIR"/capture-manifest.json "$OUTPUT_DIR"/index.html "$EMULATOR_LOG" "$CAPTURE_LOG"

cleanup() {
    if [[ -n "$EMULATOR_PID" ]] && kill -0 "$EMULATOR_PID" 2>/dev/null; then
        adb -s "$AVD_SERIAL" emu kill >/dev/null 2>&1 || true
        kill "$EMULATOR_PID" 2>/dev/null || true
        wait "$EMULATOR_PID" 2>/dev/null || true
    fi
}
trap cleanup EXIT INT TERM

report_emulator_diagnostics() {
    [[ -s "$EMULATOR_LOG" ]] || return 0

    local diagnostics line escaped
    diagnostics="$(grep -Ei 'fatal|error|panic|kvm|not found|failed|no space|disk|gpu|avd' "$EMULATOR_LOG" | tail -n 8 || true)"
    if [[ -z "$diagnostics" ]]; then
        diagnostics="$(tail -n 8 "$EMULATOR_LOG")"
    fi

    while IFS= read -r line; do
        [[ -n "$line" ]] || continue
        escaped="${line//%/%25}"
        escaped="${escaped//$'\r'/%0D}"
        printf '::error title=Emulator startup diagnostic::%s\n' "$escaped"
    done <<< "$diagnostics"

    if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
        {
            echo '### Emulator startup log (tail)'
            echo
            echo '```text'
            tail -n 80 "$EMULATOR_LOG"
            echo '```'
        } >> "$GITHUB_STEP_SUMMARY"
    fi
}

report_capture_failure() {
    [[ -s "$CAPTURE_LOG" ]] || return 0

    local diagnostics line escaped
    diagnostics="$(grep -Ei '^(e:|w:)|error:|warning:|FAILURE:|FAILURES!!!|INSTRUMENTATION_FAILED|Exception|Assertion|failed|Timed out|Could not|Unable|No Android screenshots|Execution failed' "$CAPTURE_LOG" | tail -n 20 || true)"
    if [[ -z "$diagnostics" ]]; then
        diagnostics="$(tail -n 12 "$CAPTURE_LOG")"
    fi

    while IFS= read -r line; do
        [[ -n "$line" ]] || continue
        escaped="${line//%/%25}"
        escaped="${escaped//$'\r'/%0D}"
        printf '::error title=Visual review failure details::%s\n' "$escaped"
    done <<< "$diagnostics"

    if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
        {
            echo '### Capture runner log (tail)'
            echo
            echo '```text'
            tail -n 120 "$CAPTURE_LOG"
            echo '```'
        } >> "$GITHUB_STEP_SUMMARY"
    fi
}

cd "$ROOT"
AVD_PACKAGE="system-images;android-${API_LEVEL};google_apis;x86_64"
sdkmanager --install \
    "platform-tools" \
    "platforms;android-${API_LEVEL}" \
    "build-tools;35.0.0" \
    "emulator" \
    "$AVD_PACKAGE"

printf 'no\n' | avdmanager create avd \
    --force \
    --name "$AVD_NAME" \
    --package "$AVD_PACKAGE" \
    --device pixel_2

AVD_CONFIG="$AVD_HOME/$AVD_NAME.avd/config.ini"
if [[ ! -f "$AVD_CONFIG" ]]; then
    echo "AVD configuration not found at $AVD_CONFIG" >&2
    exit 1
fi
# Keep emulator userdata small enough for GitHub-hosted runner disks. Remove any
# generated/default duplicate first so the emulator reads this value unambiguously.
sed -i '/^disk.dataPartition.size=/d' "$AVD_CONFIG"
printf '\ndisk.dataPartition.size=2G\n' >> "$AVD_CONFIG"

df -h / "$ANDROID_HOME" "$AVD_HOME"
adb start-server >/dev/null
"$ANDROID_HOME/emulator/emulator" \
    -port 5554 \
    -avd "$AVD_NAME" \
    -accel on \
    -no-window \
    -gpu swiftshader_indirect \
    -no-snapshot \
    -noaudio \
    -no-boot-anim \
    -no-metrics \
    >"$EMULATOR_LOG" 2>&1 &
EMULATOR_PID=$!

boot_deadline=$((SECONDS + 240))
emulator_ready=false
while (( SECONDS < boot_deadline )); do
    if ! kill -0 "$EMULATOR_PID" 2>/dev/null; then
        echo "::error title=Android emulator exited::The emulator stopped before ADB registered it. See the startup diagnostics below and the uploaded emulator.log."
        report_emulator_diagnostics
        tail -n 100 "$EMULATOR_LOG" >&2 || true
        exit 1
    fi

    if adb -s "$AVD_SERIAL" get-state >/dev/null 2>&1; then
        boot_completed="$(adb -s "$AVD_SERIAL" shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)"
        if [[ "$boot_completed" == "1" ]]; then
            emulator_ready=true
            break
        fi
    fi
    sleep 2
done

if [[ "$emulator_ready" != true ]]; then
    echo "::error title=Android emulator boot timeout::No booted device after four minutes. See the startup diagnostics below and the uploaded emulator.log."
    report_emulator_diagnostics
    tail -n 100 "$EMULATOR_LOG" >&2 || true
    exit 1
fi

adb -s "$AVD_SERIAL" shell input keyevent 82 >/dev/null
adb -s "$AVD_SERIAL" shell settings put global window_animation_scale 0.0 >/dev/null
adb -s "$AVD_SERIAL" shell settings put global transition_animation_scale 0.0 >/dev/null
adb -s "$AVD_SERIAL" shell settings put global animator_duration_scale 0.0 >/dev/null

set +e
bash scripts/run_android_visual_review.sh 2>&1 | tee "$CAPTURE_LOG"
PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
CAPTURE_STATUS="${PIPE_STATUS[0]}"
TEE_STATUS="${PIPE_STATUS[1]}"
if (( CAPTURE_STATUS == 0 && TEE_STATUS != 0 )); then
    CAPTURE_STATUS="$TEE_STATUS"
fi

if (( CAPTURE_STATUS != 0 )); then
    report_capture_failure
fi
exit "$CAPTURE_STATUS"
