from http.server import ThreadingHTTPServer
from api.combined_server import CombinedHandler

if __name__ == "__main__":
    with ThreadingHTTPServer(("127.0.0.1", 8090), CombinedHandler) as server:
        server.serve_forever()
