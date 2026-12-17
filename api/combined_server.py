"""Serve the iPhone UI and the JSON API from one origin."""
from http.server import SimpleHTTPRequestHandler, ThreadingHTTPServer
import os
from pathlib import Path

from .server import ApiHandler

ROOT = Path(__file__).resolve().parent.parent


class CombinedHandler(SimpleHTTPRequestHandler, ApiHandler):
    def __init__(self, *args, **kwargs):
        super().__init__(*args, directory=str(ROOT / "ios"), **kwargs)

    def list_directory(self, path):
        self.send_error(403)

    def do_GET(self):
        if self.path.split("?", 1)[0].startswith("/api/"):
            return ApiHandler.do_GET(self)
        return SimpleHTTPRequestHandler.do_GET(self)

    def do_POST(self):
        return ApiHandler.do_POST(self)

    def do_OPTIONS(self):
        return ApiHandler.do_OPTIONS(self)


def main():
    port = int(os.getenv("PORT", "8090"))
    server = ThreadingHTTPServer(("0.0.0.0", port), CombinedHandler)
    print(f"SMS Guard UI + API listening on http://127.0.0.1:{port}")
    server.serve_forever()


if __name__ == "__main__":
    main()
