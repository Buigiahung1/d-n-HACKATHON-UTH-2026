"""Optional smoke test using a local Chromium and synthetic media, no real credentials."""
from pathlib import Path
import io
import os
import secrets
import tempfile
import threading

import numpy as np
import soundfile as sf
from playwright.sync_api import sync_playwright, expect
from api.secure import create
from api.test_guards import clip


def run():
    password = secrets.token_hex(16)
    buf = io.BytesIO()
    data = np.random.default_rng(99).normal(0, .03, 128000)
    data[64000:] = 0
    sf.write(buf, data, 16000, format="WAV")
    with tempfile.TemporaryDirectory() as folder, create(
        Path(folder)/"demo.db", secrets.token_bytes(32), secrets.token_hex(32),
        judge=secrets.token_hex(32)) as server:
        server.passwords={"judge": password.encode()}
        threading.Thread(target=server.serve_forever,daemon=True).start()
        try:
            with sync_playwright() as pw:
                browser=pw.chromium.launch(executable_path=os.getenv("UTH_CHROMIUM"))
                page=browser.new_page()
                errors=[]
                page.on("pageerror", lambda e: errors.append(str(e)))
                page.goto("http://127.0.0.1:%d/" % server.server_port)
                page.fill("#password",password)
                page.click("#login")
                expect(page.locator("#state")).to_contain_text("Giám khảo")
                for mode, name, mime, raw, phrase in (
                    ("media","test.wav","audio/wav",buf.getvalue(),"4.00–8.00"),
                    ("video","test.mp4","video/mp4",clip(),"không thấy mặt")):
                    page.click('[data-mode="%s"]' % mode)
                    page.set_input_files("#file",dict(name=name,mimeType=mime,buffer=raw))
                    page.click("#submit")
                    expect(page.locator("#result")).to_contain_text(phrase,timeout=45000)
                    print(mode,"PASS")
                browser.close()
                if errors:
                    raise RuntimeError(errors)
        finally:
            server.shutdown()


if __name__ == "__main__":
    run()
