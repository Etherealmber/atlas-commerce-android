#!/usr/bin/env bash
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
APP_ID="ma.etherealmber.atlascommerce"
TEST_CLASS="ma.etherealmber.atlascommerce.ui.screens.VisualReviewCaptureTest"
SERVER_URL="${SCREENSHOT_SERVER_URL:-https://stock.afmarbre.com}"
OUTPUT_DIR="${ANDROID_VISUAL_REVIEW_DIR:-${RUNNER_TEMP:-/tmp}/atlas-android-visual-review}"

cd "$ROOT"
mkdir -p "$OUTPUT_DIR"
rm -f "$OUTPUT_DIR"/*.png "$OUTPUT_DIR"/capture-manifest.json "$OUTPUT_DIR"/index.html

./gradlew :app:assembleDebug :app:assembleDebugAndroidTest --build-cache --console=plain
adb wait-for-device
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb install -r app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk

# Use a disposable clean install so server selection and the public demo sign-in are reproducible.
adb shell pm clear "$APP_ID" >/dev/null
adb shell settings put system system_locales en-US >/dev/null 2>&1 || true
adb shell pm grant "$APP_ID" android.permission.CAMERA >/dev/null 2>&1 || true
adb shell pm grant "$APP_ID" android.permission.POST_NOTIFICATIONS >/dev/null 2>&1 || true

TEST_PACKAGE="${APP_ID}.test"
TEST_LOG="$OUTPUT_DIR/instrumentation.log"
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
adb shell am instrument -w -r \
  -e server_url "$SERVER_URL" \
  -e class "$TEST_CLASS" \
  "$TEST_PACKAGE/androidx.test.runner.AndroidJUnitRunner" >"$TEST_LOG" 2>&1
TEST_STATUS=$?
set -e
cat "$TEST_LOG"

if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|shortMsg=Process crashed' "$TEST_LOG"; then
  TEST_STATUS=1
fi
if (( TEST_STATUS != 0 )); then
  report_instrumentation_diagnostics
fi

# Screens are written inside the debuggable app's private files directory. run-as keeps this
# extraction reliable on Android 11+ scoped storage without adding public-storage permissions.
CAPTURE_FILES="$(adb shell run-as "$APP_ID" ls files/atlas-visual-review 2>/dev/null | tr -d '\r' || true)"
if [[ -n "$CAPTURE_FILES" ]]; then
  while IFS= read -r file_name; do
    [[ "$file_name" =~ ^[A-Za-z0-9_-]+\.png$|^capture-manifest\.json$ ]] || continue
    adb exec-out run-as "$APP_ID" cat "files/atlas-visual-review/$file_name" > "$OUTPUT_DIR/$file_name"
  done <<< "$CAPTURE_FILES"
fi

if compgen -G "$OUTPUT_DIR/*.png" >/dev/null; then
  python3 scripts/build_android_visual_review.py "$OUTPUT_DIR"
else
  echo "No Android screenshots were captured; see instrumentation.log." >&2
  TEST_STATUS=1
fi

exit "$TEST_STATUS"
