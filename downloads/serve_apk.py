from http.server import BaseHTTPRequestHandler, HTTPServer
from pathlib import Path
from threading import Timer
import secrets


apk = Path(__file__).resolve().parent / "AntiScam-UTH-767da08-syncTest.apk"
host = "172.21.16.50"
port = 8765
token = secrets.token_urlsafe(24)
route = f"/download/{token}/AntiScam-UTH-767da08-syncTest.apk"


class Handler(BaseHTTPRequestHandler):
    def do_GET(self):
        if self.path != route:
            self.send_error(404)
            return
        self.send_response(200)
        self.send_header("Content-Type", "application/vnd.android.package-archive")
        self.send_header("Content-Disposition", 'attachment; filename="AntiScam-UTH-767da08-syncTest.apk"')
        self.send_header("Content-Length", str(apk.stat().st_size))
        self.end_headers()
        with apk.open("rb") as source:
            while data := source.read(1024 * 1024):
                self.wfile.write(data)


server = HTTPServer((host, port), Handler)
print(f"http://{host}:{port}{route}", flush=True)
Timer(1800, server.shutdown).start()
server.serve_forever()
server.server_close()
