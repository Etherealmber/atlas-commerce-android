import sys
import tempfile
import unittest
from contextlib import redirect_stdout
from io import StringIO
from pathlib import Path
from unittest.mock import patch

from gradle_retry import is_retryable_maven_rate_limit, run_with_retries, should_retry


MAVEN_429 = """
Execution failed for task ':app:processDebugNavigationResources'.
Could not resolve all files for configuration ':app:debugRuntimeClasspath'.
Could not resolve com.google.guava:guava:31.1-android.
Could not get resource 'https://repo.maven.apache.org/maven2/com/google/guava/guava/31.1-android/guava-31.1-android.pom'.
Could not GET 'https://repo.maven.apache.org/maven2/com/google/guava/guava/31.1-android/guava-31.1-android.pom'.
Received status code 429 from server: Too Many Requests
"""


class GradleRetryTest(unittest.TestCase):
    def test_recognizes_maven_central_429_from_dependency_resolution(self):
        self.assertTrue(is_retryable_maven_rate_limit(MAVEN_429))
        self.assertTrue(should_retry(1, MAVEN_429, attempt=1, max_attempts=4))

    def test_does_not_retry_application_429_or_unrelated_build_errors(self):
        application_response = "HTTP 429 from https://api.example.test/agent/chat"
        compilation_error = "e: Unresolved reference: unknownSymbol\nBUILD FAILED"
        self.assertFalse(is_retryable_maven_rate_limit(application_response))
        self.assertFalse(is_retryable_maven_rate_limit(compilation_error))
        self.assertFalse(should_retry(1, application_response, attempt=1, max_attempts=4))
        self.assertFalse(should_retry(1, compilation_error, attempt=1, max_attempts=4))

    def test_does_not_retry_maven_failure_without_429(self):
        not_found = MAVEN_429.replace("429 from server: Too Many Requests", "404 from server: Not Found")
        self.assertFalse(is_retryable_maven_rate_limit(not_found))

    def test_retry_is_bounded_by_configured_attempt_count(self):
        self.assertTrue(should_retry(1, MAVEN_429, attempt=3, max_attempts=4))
        self.assertFalse(should_retry(1, MAVEN_429, attempt=4, max_attempts=4))
        self.assertFalse(should_retry(0, MAVEN_429, attempt=1, max_attempts=4))

    def test_full_command_must_succeed_on_retry(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            root = Path(temp_dir)
            log = root / "gradle.log"
            state = root / "attempt-state"
            command_source = (
                "from pathlib import Path; import sys; state = Path(sys.argv[1]); "
                "print('BUILD SUCCESSFUL') if state.exists() else "
                "(state.write_text('retry'), print(sys.argv[2]), sys.exit(1))"
            )
            with redirect_stdout(StringIO()):
                result = run_with_retries(
                    [sys.executable, "-c", command_source, str(state), MAVEN_429],
                    log_path=log,
                    max_attempts=2,
                    initial_delay_seconds=0,
                    sleep=lambda _seconds: None,
                )
            self.assertEqual(0, result)
            self.assertIn("BUILD SUCCESSFUL", log.read_text(encoding="utf-8"))

    def test_persistent_maven_429_stays_a_failure_after_retry_limit(self):
        with tempfile.TemporaryDirectory() as temp_dir:
            log = Path(temp_dir) / "gradle.log"
            outputs = iter([(1, MAVEN_429), (1, MAVEN_429)])
            with patch("gradle_retry._run_attempt", side_effect=lambda _command, _log: next(outputs)):
                with patch("gradle_retry.shutil.copyfile"):
                    result = run_with_retries(
                        ["./gradlew", "test"],
                        log_path=log,
                        max_attempts=2,
                        initial_delay_seconds=0,
                        sleep=lambda _seconds: None,
                    )
            self.assertNotEqual(0, result)


if __name__ == "__main__":
    unittest.main()
