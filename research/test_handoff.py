from hashlib import sha256
import io
from pathlib import Path
from tempfile import TemporaryDirectory
import unittest
from zipfile import ZipFile
from research.handoff_check import verify, flags


class Handoff(unittest.TestCase):
    def test_python_operator_is_not_an_address(self):
        self.assertNotIn("mail",flags(b"values = matrix@np.bincount(labels)",".py"))
        self.assertIn("mail",flags(b'contact="fixture@example.invalid"',".py"))
        self.assertIn("mail",flags(b"# fixture@example.invalid", ".py"))

    def test_no_complete_mobile_number_in_android_samples(self):
        app=Path(__file__).resolve().parents[1]/"app/src/main/java/com/uth/smsguard/UthApp.kt"
        section=app.read_bytes().split(b'"samples" -> {',1)[1].split(b'"gallery_picker" -> {',1)[0]
        self.assertNotIn("phone_vn",flags(section))

    def test_redacted_indicators(self):
        for payload in (b'email=fixture@example.invalid',b'ZALO_BOT_TOKEN='+b'x'*23,
                        b'{"password":"'+b'z'*19+b'"}',b"call +84 912 345 678"):
            self.assertTrue(flags(payload))
            self.assertNotIn("example.invalid",repr(flags(payload)))
        self.assertFalse(flags(b'os.getenv("ZALO_BOT_TOKEN")'))

    def test_bad_member_and_unlisted_file(self):
        with TemporaryDirectory() as d:
            f=Path(d)/"test.zip"
            with ZipFile(f,"w") as z:
                z.writestr("kit/../bad",b"data")
                z.writestr("kit/SHA256SUMS.txt","")
            with self.assertRaises(ValueError):
                verify(f)
            with ZipFile(f,"w") as z:
                z.writestr("kit/info.md",b"data")
                z.writestr("kit/SHA256SUMS.txt","")
            with self.assertRaises(ValueError):
                verify(f)

    def test_nested_private_material(self):
        with TemporaryDirectory() as d:
            nested=io.BytesIO()
            with ZipFile(nested,"w") as z:
                z.writestr("docProps/core.xml","mail=fixture@example.invalid")
            body=nested.getvalue()
            f=Path(d)/"test.zip"
            with ZipFile(f,"w") as z:
                z.writestr("kit/a.xlsx",body)
                z.writestr("kit/SHA256SUMS.txt",sha256(body).hexdigest()+"  a.xlsx\n")
            report=verify(f)
            self.assertTrue(report["findings"])
            self.assertNotIn("example.invalid",repr(report))
