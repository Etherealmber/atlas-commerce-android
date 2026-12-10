#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_ID="ma.etherealmber.atlascommerce"
TEST_CLASS="ma.etherealmber.atlascommerce.ui.screens.VisualReviewCaptureTest"
SERVER_URL="${SCREENSHOT_SERVER_URL:-https://stock.afmarbre.com}"
OUTPUT_DIR="${ANDROID_VISUAL_REVIEW_DIR:-${RUNNER_TEMP:-/tmp}/atlas-android-visual-review}"
GALLERY_DIR="${ANDROID_VISUAL_REVIEW_GALLERY_DIR:-$OUTPUT_DIR}"
CAPTURE_PROFILE="${ANDROID_VISUAL_REVIEW_PROFILE:-phone}"
CAPTURE_NAVIGATION_MODE="${ANDROID_VISUAL_REVIEW_NAVIGATION_MODE:-system}"
BUILD_LOG="$OUTPUT_DIR/gradle-build.log"
BUILD_TIMEOUT_SECONDS="${ANDROID_VISUAL_REVIEW_BUILD_TIMEOUT_SECONDS:-900}"

if [[ "$CAPTURE_PROFILE" != "phone" && "$CAPTURE_PROFILE" != "tablet" ]]; then
  echo "Unsupported Android visual-review profile: $CAPTURE_PROFILE (expected phone or tablet)." >&2
  exit 2
fi
if [[ "$CAPTURE_NAVIGATION_MODE" != "system" && "$CAPTURE_NAVIGATION_MODE" != "three-button" && "$CAPTURE_NAVIGATION_MODE" != "gestural" ]]; then
  echo "Unsupported Android navigation mode: $CAPTURE_NAVIGATION_MODE (expected system, three-button, or gestural)." >&2
  exit 2
fi

cd "$ROOT"
mkdir -p "$OUTPUT_DIR" "$GALLERY_DIR"
rm -f "$OUTPUT_DIR"/*.png "$OUTPUT_DIR"/capture-manifest.json "$OUTPUT_DIR"/index.html "$BUILD_LOG"

set +e
timeout --kill-after=30s "${BUILD_TIMEOUT_SECONDS}s" \
  ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --build-cache --console=plain 2>&1 | tee "$BUILD_LOG"
BUILD_PIPE_STATUS=("${PIPESTATUS[@]}")
set -e
BUILD_STATUS="${BUILD_PIPE_STATUS[0]}"
if (( BUILD_STATUS == 0 && BUILD_PIPE_STATUS[1] != 0 )); then
  BUILD_STATUS="${BUILD_PIPE_STATUS[1]}"
fi
if (( BUILD_STATUS != 0 )); then
  if (( BUILD_STATUS == 124 )); then
    echo "::error title=Android APK build timeout::Gradle build exceeded ${BUILD_TIMEOUT_SECONDS} seconds."
  fi
  exit "$BUILD_STATUS"
fi
timeout --kill-after=10s 60s adb wait-for-device
timeout --kill-after=10s 120s adb install -r app/build/outputs/apk/debug/app-debug.apk
timeout --kill-after=10s 120s adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# Use a disposable clean install so server selection and the public demo sign-in are reproducible.
timeout --kill-after=10s 30s adb shell pm clear "$APP_ID" >/dev/null
timeout --kill-after=10s 30s adb shell settings put system system_locales en-US >/dev/null 2>&1 || true
timeout --kill-after=10s 30s adb shell pm grant "$APP_ID" android.permission.CAMERA >/dev/null 2>&1 || true
timeout --kill-after=10s 30s adb shell pm grant "$APP_ID" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

TEST_PACKAGE="${APP_ID}.test"
TEST_LOG="$OUTPUT_DIR/instrumentation.log"
INSTRUMENTATION_TIMEOUT_SECONDS="${ANDROID_VISUAL_REVIEW_INSTRUMENTATION_TIMEOUT_SECONDS:-900}"
report_instrumentation_diagnostics() {
  [[ -s "$TEST_LOG" ]] || return 0

  local diagnostics line escaped
  diagnostics="$(grep -Ei 'FAILURES!!!|INSTRUMENTATION_FAILED|shortMsg=|Exception|Assertion|Error|failed|Timed out|Could not|Unable to' "$TEST_LOG" | tail -n 20 || true)"
  if [[ -z "$diagnostics" ]]; then
    diagnostics="$(tail -n 20 "$TEST_LOG")"
  fi

  while IFS= read -r line; do
    [[ -n "$line" ]] || continue
    escaped="${line//%/%25}"
    escaped="${escaped//$'\r'/%0D}"
    printf '::error title=Visual review instrumentation::%s\n' "$escaped"
  done <<< "$diagnostics"

  if [[ -n "${GITHUB_STEP_SUMMARY:-}" ]]; then
    {
      echo '### Instrumentation log (tail)'
      echo
      echo '```text'
      tail -n 120 "$TEST_LOG"
      echo '```'
    } >> "$GITHUB_STEP_SUMMARY"
  fi
}
set +e
timeout --kill-after=30s "${INSTRUMENTATION_TIMEOUT_SECONDS}s" \
  adb shell am instrument -w -r \
  -e server_url "$SERVER_URL" \
  -e capture_profile "$CAPTURE_PROFILE" \
  -e navigation_mode "$CAPTURE_NAVIGATION_MODE" \
  -e class "$TEST_CLASS" \
  "$TEST_PACKAGE/androidx.test.runner.AndroidJUnitRunner" >"$TEST_LOG" 2>&1
TEST_STATUS=$?
set -e
if (( TEST_STATUS == 124 )); then
  printf '\nVisual review instrumentation timed out after %s seconds.\n' \
    "$INSTRUMENTATION_TIMEOUT_SECONDS" >> "$TEST_LOG"
  adb shell am force-stop "$TEST_PACKAGE" >/dev/null 2>&1 || true
  adb shell am force-stop "$APP_ID" >/dev/null 2>&1 || true
fi
cat "$TEST_LOG"

if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|shortMsg=Process crashed' "$TEST_LOG"; then
  TEST_STATUS=1
fi
if (( TEST_STATUS != 0 )); then
  report_instrumentation_diagnostics
fi

# Screens are written inside the debuggable app's private files directory. run-as keeps this
# extraction reliable on Android 11+ scoped storage without adding public-storage permissions.
CAPTURE_FILES="$(timeout --kill-after=10s 30s adb shell run-as "$APP_ID" ls files/atlas-visual-review 2>/dev/null | tr -d '\r' || true)"
if [[ -n "$CAPTURE_FILES" ]]; then
  while IFS= read -r file_name; do
    [[ "$file_name" =~ ^[A-Za-z0-9_-]+\.png$|^capture-manifest\.json$|^capture-progress\.txt$ ]] || continue
    timeout --kill-after=10s 30s adb exec-out run-as "$APP_ID" cat "files/atlas-visual-review/$file_name" > "$OUTPUT_DIR/$file_name"
  done <<< "$CAPTURE_FILES"
fi

if compgen -G "$OUTPUT_DIR/*.png" >/dev/null; then
  python3 scripts/build_android_visual_review.py "$GALLERY_DIR"
else
  echo "No Android screenshots were captured; see instrumentation.log." >&2
  TEST_STATUS=1
fi

if (( TEST_STATUS != 0 )) && [[ -s "$OUTPUT_DIR/capture-progress.txt" ]]; then
  echo '--- Android UI capture progress ---' >&2
  cat "$OUTPUT_DIR/capture-progress.txt" >&2
  LAST_PROGRESS="$(tail -n 1 "$OUTPUT_DIR/capture-progress.txt")"
  LAST_PROGRESS="${LAST_PROGRESS//%/%25}"
  LAST_PROGRESS="${LAST_PROGRESS//$'\r'/%0D}"
  printf '::error title=Last Android UI capture progress::%s\n' "$LAST_PROGRESS"
fi

exit "$TEST_STATUS"
