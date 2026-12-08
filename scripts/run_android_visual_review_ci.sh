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
PROGRESS_LOG="$OUTPUT_DIR/progress.log"
SDK_LICENSE_LOG="$OUTPUT_DIR/sdk-licenses.log"
SDKMANAGER_LOG="$OUTPUT_DIR/sdkmanager.log"
AVDMANAGER_LOG="$OUTPUT_DIR/avdmanager.log"
ADB_SETUP_LOG="$OUTPUT_DIR/adb-setup.log"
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
rm -f "$OUTPUT_DIR"/*.png "$OUTPUT_DIR"/capture-manifest.json "$OUTPUT_DIR"/index.html \
    "$EMULATOR_LOG" "$CAPTURE_LOG" "$PROGRESS_LOG" "$SDK_LICENSE_LOG" \
    "$SDKMANAGER_LOG" "$AVDMANAGER_LOG" "$ADB_SETUP_LOG"
: > "$ADB_SETUP_LOG"

progress() {
    printf '[%s] %s\n' "$(date -u +%FT%TZ)" "$1" | tee -a "$PROGRESS_LOG"
}

report_progress_tail() {
    [[ -s "$PROGRESS_LOG" ]] || return 0

    local line escaped
    while IFS= read -r line; do
        [[ -n "$line" ]] || continue
        escaped="${line//%/%25}"
        escaped="${escaped//$'\r'/%0D}"
        printf '::error title=Visual review progress::%s\n' "$escaped"
    done < <(tail -n 12 "$PROGRESS_LOG")
}

report_log_diagnostics() {
    local title="$1" log_file="$2" diagnostics line escaped
    [[ -s "$log_file" ]] || return 0

    diagnostics="$(grep -Ei 'error|fatal|panic|failed|timeout|not found|license|kvm' "$log_file" | tail -n 10 || true)"
    if [[ -z "$diagnostics" ]]; then
        diagnostics="$(tail -n 10 "$log_file")"
    fi
    while IFS= read -r line; do
        [[ -n "$line" ]] || continue
        escaped="${line//%/%25}"
        escaped="${escaped//$'\r'/%0D}"
        printf '::error title=%s::%s\n' "$title" "$escaped"
    done <<< "$diagnostics"
}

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

run_device_setup() {
    local description="$1" status
    shift
    progress "$description"
    if timeout --kill-after=10s 30s adb -s "$AVD_SERIAL" shell "$@" >> "$ADB_SETUP_LOG" 2>&1; then
        status=0
    else
        status=$?
    fi
    if (( status != 0 )); then
        echo "::error title=Android emulator setup failed::$description failed with status $status."
        report_log_diagnostics "ADB setup diagnostic" "$ADB_SETUP_LOG"
        report_emulator_diagnostics
        report_progress_tail
        return "$status"
    fi
    progress "$description completed"
}

handle_unexpected_failure() {
    local status="$1" line="${BASH_LINENO[0]:-unknown}"
    trap - ERR
    echo "::error title=Unexpected Android visual-review setup failure::Command failed with status $status near line $line."
    report_progress_tail
    report_log_diagnostics "ADB setup diagnostic" "$ADB_SETUP_LOG"
    report_emulator_diagnostics
    exit "$status"
}

report_capture_failure() {
    report_progress_tail
    report_log_diagnostics "ADB setup diagnostic" "$ADB_SETUP_LOG"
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

trap 'handle_unexpected_failure "$?"' ERR

cd "$ROOT"
AVD_PACKAGE="system-images;android-${API_LEVEL};google_apis;x86_64"
progress "Accepting Android SDK licenses"
trap - ERR
set +e
yes | timeout --kill-after=30s 180s sdkmanager --licenses >"$SDK_LICENSE_LOG" 2>&1
LICENSE_PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
trap 'handle_unexpected_failure "$?"' ERR
LICENSE_STATUS="${LICENSE_PIPE_STATUS[1]}"
if (( LICENSE_STATUS != 0 )); then
    echo "::error title=Android SDK license setup failed::sdkmanager --licenses exited with status $LICENSE_STATUS."
    report_log_diagnostics "Android SDK license diagnostic" "$SDK_LICENSE_LOG"
    exit "$LICENSE_STATUS"
fi

progress "Installing Android platform, emulator, and API ${API_LEVEL} image (10-minute limit)"
trap - ERR
set +e
timeout --kill-after=30s 600s sdkmanager --install \
    "platform-tools" \
    "platforms;android-${API_LEVEL}" \
    "build-tools;35.0.0" \
    "emulator" \
    "$AVD_PACKAGE" 2>&1 | tee "$SDKMANAGER_LOG"
SDK_PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
trap 'handle_unexpected_failure "$?"' ERR
SDK_STATUS="${SDK_PIPE_STATUS[0]}"
if (( SDK_STATUS == 0 && SDK_PIPE_STATUS[1] != 0 )); then
    SDK_STATUS="${SDK_PIPE_STATUS[1]}"
fi
if (( SDK_STATUS != 0 )); then
    echo "::error title=Android SDK installation failed::sdkmanager exited with status $SDK_STATUS."
    report_log_diagnostics "Android SDK installation diagnostic" "$SDKMANAGER_LOG"
    exit "$SDK_STATUS"
fi
progress "Android SDK packages installed"

progress "Creating Pixel 2 API ${API_LEVEL} emulator profile (2-minute limit)"
trap - ERR
set +e
printf 'no\n' | timeout --kill-after=15s 120s avdmanager create avd \
    --force \
    --name "$AVD_NAME" \
    --package "$AVD_PACKAGE" \
    --device pixel_2 2>&1 | tee "$AVDMANAGER_LOG"
AVD_PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
trap 'handle_unexpected_failure "$?"' ERR
AVD_STATUS="${AVD_PIPE_STATUS[1]}"
if (( AVD_STATUS == 0 && AVD_PIPE_STATUS[2] != 0 )); then
    AVD_STATUS="${AVD_PIPE_STATUS[2]}"
fi
if (( AVD_STATUS != 0 )); then
    echo "::error title=Android AVD creation failed::avdmanager exited with status $AVD_STATUS."
    report_log_diagnostics "Android AVD diagnostic" "$AVDMANAGER_LOG"
    exit "$AVD_STATUS"
fi
progress "Android emulator profile created"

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
progress "Starting x86_64 emulator with KVM acceleration"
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
progress "Android emulator reached sys.boot_completed"

run_device_setup "Dismissing the emulator keyguard" input keyevent 82 || exit $?
run_device_setup "Disabling window animations" settings put global window_animation_scale 0.0 || exit $?
run_device_setup "Disabling transition animations" settings put global transition_animation_scale 0.0 || exit $?
run_device_setup "Disabling animator duration scale" settings put global animator_duration_scale 0.0 || exit $?

progress "Starting APK build and Android UI capture"
trap - ERR
set +e
bash scripts/run_android_visual_review.sh 2>&1 | tee "$CAPTURE_LOG"
PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
trap 'handle_unexpected_failure "$?"' ERR
CAPTURE_STATUS="${PIPE_STATUS[0]}"
TEE_STATUS="${PIPE_STATUS[1]}"
if (( CAPTURE_STATUS == 0 && TEE_STATUS != 0 )); then
    CAPTURE_STATUS="$TEE_STATUS"
fi

if (( CAPTURE_STATUS != 0 )); then
    report_capture_failure
fi
exit "$CAPTURE_STATUS"
