import hashlib
from pathlib import Path
import subprocess
import tempfile
import unittest
from unittest.mock import patch

import honor


class UsbTests(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        base = patch.object(honor, "BASE", Path(directory.name))
        self.base = base.start()
        self.addCleanup(base.stop)
        self.target = ("adb", "-s", "test-device")

    @patch("honor.run", return_value=b"unknown-device")
    def test_reject_wrong_phone_before_shell(self, run):
        with self.assertRaises(ValueError):
            honor.device("adb", "bad-pin")
        run.assert_called_once_with("adb", "-d", "get-serialno")

    @patch("honor.run")
    def test_pairing_and_profile(self, run):
        pin = hashlib.sha256(b"test-device\n").hexdigest()
        run.side_effect = [b"test-device", b"EBG-AN10", b"0"]
        self.assertEqual(honor.device("adb", pin), self.target)
        run.side_effect = [b"test-device", b"EBG-AN10", b"10"]
        with self.assertRaises(ValueError):
            honor.device("adb", pin)

    @patch("honor.run")
    def test_no_root_no_restart(self, run):
        run.side_effect = [b"1", subprocess.CalledProcessError(1, "su")]
        self.assertEqual(honor.check(self.target, True), "Root unavailable")
        self.assertEqual(run.call_count, 2)

    @patch("honor.run")
    def test_pause_prevents_recovery(self, run):
        (self.base / "pause-ssh").touch()
        run.side_effect = [b"1", b"0", b"LISTEN 0 128 127.0.0.1:80220 *:*"]
        self.assertEqual(honor.check(self.target, True), "SSH recovery paused")

    @patch("honor.time.sleep")
    @patch("honor.run")
    def test_check_recovery_and_recheck(self, run, sleep):
        run.side_effect = [b"1", b"0", b"", b"package:com.termux uid:10123",
                           b"", b"LISTEN 0 128 127.0.0.1:8022 *:*"]
        self.assertEqual(honor.check(self.target, True), "Root active, USB SSH listening")
        self.assertIn("su -d -g 10123 -G 3003 10123", run.call_args_list[4][0][-1])

    @patch("honor.subprocess.call", side_effect=KeyboardInterrupt)
    @patch("honor.run")
    def test_interrupted_session_removes_own_forward(self, run, ssh):
        run.side_effect = [b"package:com.termux.api uid:10124\npackage:com.termux uid:10123",
                           b"45678", b""]
        with self.assertRaises(KeyboardInterrupt):
            honor.ssh(self.target, ["id"])
        self.assertIn("u0_a123@127.0.0.1", ssh.call_args[0][0])
        run.assert_called_with(*self.target, "forward", "--remove", "tcp:45678")


if __name__ == "__main__":
    unittest.main()
