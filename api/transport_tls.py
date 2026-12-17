"""Optional TLS loopback listener sharing an existing server's sessions and limits."""
from http.server import ThreadingHTTPServer
import ssl
import threading


class TLSLoopback(ThreadingHTTPServer):
    def finish_request(self,request,client_address):
        # Handshake in a request thread, not on the accepting socket.
        request.settimeout(8)
        try:
            with self.context.wrap_socket(request,server_side=True) as channel:
                self.RequestHandlerClass(channel,client_address,self.service)
        except (ssl.SSLError,TimeoutError,ConnectionError):
            # Never echo TLS details or fall back to plaintext on this port.
            return


def start_https(service,env,*,port=None):
    cert,key=env.get("UTH_TLS_CERT"),env.get("UTH_TLS_KEY")
    if not cert and not key and not env.get("UTH_TLS_PORT"):
        return None
    if not cert or not key:
        raise ValueError("TLS requires both certificate and private key")
    if port is None:
        port=int(env.get("UTH_TLS_PORT","8443"))
        if not 1<=port<=65535:
            raise ValueError("Invalid TLS port")
    if getattr(service,"https",None):
        raise ValueError("TLS listener already active")
    context=ssl.SSLContext(ssl.PROTOCOL_TLS_SERVER)
    context.minimum_version=ssl.TLSVersion.TLSv1_2
    context.load_cert_chain(cert,key,password=lambda: env.get("UTH_TLS_KEY_PASSWORD",""))
    listener=TLSLoopback(("127.0.0.1",port),service.RequestHandlerClass)
    listener.context=context
    listener.service=service
    thread=threading.Thread(target=listener.serve_forever,daemon=True,name="uth-tls")
    try:
        thread.start()
    except Exception:
        listener.server_close()
        raise
    service.https=listener
    return listener
