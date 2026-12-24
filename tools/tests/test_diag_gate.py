#!/usr/bin/env python3
"""diag_gate.py 判定逻辑单测：坏证据必须判红，好证据必须放行，系统进程崩溃不误伤。"""
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent.parent))
from diag_gate import check_scenarios, check_startup, check_upgrade  # noqa: E402

DASH_XML = '<hierarchy><node text="Dashboard" content-desc="" bounds="[0,0][320,60]"/></hierarchy>'
ONB_XML = '<hierarchy><node text="" content-desc="App icon option" bounds="[0,0][100,100]"/></hierarchy>'
APP_FATAL = "FATAL EXCEPTION: main\nProcess: com.focus.app, PID: 1234\njava.lang.RuntimeException: x\n"
SYS_FATAL = "FATAL EXCEPTION: main\nProcess: com.android.permissioncontroller, PID: 999\njava.lang.RuntimeException: y\n"


def write(d: Path, name: str, text: str) -> None:
    (d / name).write_text(text, encoding="utf-8")


class DiagGateTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.d = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def _seed_startup_ok(self):
        write(self.d, "install.txt", "Performing Streamed Install\nSuccess\n")
        write(self.d, "resolve.txt", "priority=0 preferredOrder=0\ncom.focus.app/.Launcher1\n")
        write(self.d, "summary.txt", "FATAL_FOUND=0\n")
        for n in ("pid1.txt", "pid1_after_allow.txt", "pid2.txt", "pid3.txt"):
            write(self.d, n, "4321\n")

    def test_startup_pass_and_empty_pid_fail(self):
        self._seed_startup_ok()
        self.assertEqual(check_startup(self.d), [])
        write(self.d, "pid2.txt", "")
        self.assertTrue(any("pid2.txt" in r for r in check_startup(self.d)))

    def test_startup_ignores_system_fatal_but_catches_app_fatal(self):
        self._seed_startup_ok()
        write(self.d, "logcat2.txt", SYS_FATAL)
        self.assertEqual(check_startup(self.d), [])
        write(self.d, "logcat2.txt", APP_FATAL)
        self.assertTrue(check_startup(self.d))

    def _seed_upgrade_ok(self):
        write(self.d, "install_old.txt", "Success\n")
        write(self.d, "install_new_over_old.txt", "Success\n")
        write(self.d, "old_pid.txt", "100\n")
        write(self.d, "new_pid.txt", "200\n")
        write(self.d, "summary.txt", "FATAL_FOUND=0\n")
        write(self.d, "act_new.txt", "ActivityRecord{1 u0 com.focus.app/.Launcher2}\n")

    def test_upgrade_requires_success_and_new_pid(self):
        self._seed_upgrade_ok()
        self.assertEqual(check_upgrade(self.d), [])
        write(self.d, "install_new_over_old.txt", "Failure [INSTALL_FAILED_VERSION_DOWNGRADE]\n")
        self.assertTrue(check_upgrade(self.d))

    def test_upgrade_fails_on_new_fatal(self):
        self._seed_upgrade_ok()
        write(self.d, "logcat_new.txt", APP_FATAL)
        self.assertTrue(check_upgrade(self.d))

    def _seed_scenarios_ok(self):
        write(self.d, "install.txt", "Success\n")
        write(self.d, "states.txt", "state=after_finish pid=200\n")
        write(self.d, "pid_after_finish.txt", "200\n")
        write(self.d, "pid_relaunch_after_finish.txt", "201\n")
        write(self.d, "pid_corrupt.txt", "202\n")
        write(self.d, "resolve_after_finish.txt", "com.focus.app/.Launcher2\n")
        write(self.d, "corrupt_verify.txt", "corrupt-garbage\n")
        write(self.d, "ui_after_finish.xml", DASH_XML)
        write(self.d, "ui_relaunch.xml", DASH_XML)

    def test_scenarios_pass_and_require_dashboard_after_finish_and_relaunch(self):
        self._seed_scenarios_ok()
        self.assertEqual(check_scenarios(self.d), [])
        write(self.d, "ui_after_finish.xml", ONB_XML)
        self.assertTrue(check_scenarios(self.d))
        write(self.d, "ui_after_finish.xml", DASH_XML)
        write(self.d, "ui_relaunch.xml", ONB_XML)
        self.assertTrue(check_scenarios(self.d))

    def test_scenarios_fail_on_missing_step_node(self):
        self._seed_scenarios_ok()
        write(self.d, "states.txt", "STEP_FAILED=finish_button\n")
        self.assertTrue(check_scenarios(self.d))


if __name__ == "__main__":
    unittest.main()
