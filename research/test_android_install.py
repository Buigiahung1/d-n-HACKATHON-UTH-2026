"""Mock ADB only. No device or installed application is modified."""
from pathlib import Path
from unittest import TestCase, mock
from research import android_install as runner


class InstallTests(TestCase):
    def setUp(self):
        self.calls = []
        self.devices = "List of devices attached\nemulator-5554\tdevice\n"
        self.mappings = ""
        self.pkg = "package:/data/app/uth/base.apk"
        self.health = True
        self.adb = Path("fixture/adb.exe")

    def command(self, *args):
        self.calls.append(args)
        if args == ("devices",):
            return self.devices
        self.assertEqual(args[:2], ("-s", "emulator-5554"))
        if args[2:4] == ("install", "-r"):
            return "Success"
        if args[2:5] == ("shell", "pm", "path"):
            return self.pkg
        if args[2:] == ("reverse", "--list"):
            return self.mappings
        if args[2:] == ("reverse", "--no-rebind", "tcp:8091", "tcp:8091"):
            return ""
        if args[2:4] == ("shell","-T") and "toybox nc" in args[4]:
            return 'HTTP/1.0 200 OK\r\nContent-Type: application/json\r\n\r\n{"api":"ready"}'
        self.fail("Unexpected ADB command")

    def run_install(self):
        with mock.patch.object(runner, "host_ready", return_value=self.health):
            return runner.install(self.command, Path("fixture.apk"))

    def test_success(self):
        self.assertEqual(self.run_install(), 0)
        self.assertEqual(self.calls[1][2:], ("install", "-r", "fixture.apk"))
        self.assertFalse(any("uninstall" in cmd for cmd in self.calls))

    def test_no_device_or_ambiguous(self):
        for devices in ("", "x unauthorized", "x offline", "a device\nb device", "a device\nb unauthorized"):
            self.devices = devices
            self.calls.clear()
            self.assertEqual(self.run_install(), 2)
            self.assertEqual(self.calls, [("devices",)])

    def test_no_api(self):
        self.health = False
        self.assertEqual(self.run_install(), 3)
        self.assertFalse(any("reverse" in cmd for cmd in self.calls))

    def test_no_replace_existing_tunnel(self):
        self.mappings = "UsbFfs tcp:8091 tcp:5000"
        self.assertEqual(self.run_install(), 3)
        self.assertFalse(any("--no-rebind" in cmd for cmd in self.calls))

    def test_existing_tunnel(self):
        self.mappings = "UsbFfs tcp:8091 tcp:8091"
        self.assertEqual(self.run_install(), 0)
        self.assertFalse(any("--no-rebind" in cmd for cmd in self.calls))

    def test_install_verification(self):
        self.pkg = ""
        self.assertEqual(self.run_install(), 1)

    def test_rejects_malformed_health(self):
        for data in ("", "HTTP/1.0 500 Error\n\n{}", 'HTTP/1.1 200 OK\n\n{"api":"down"}'):
            self.assertFalse(runner.device_ready(data))
