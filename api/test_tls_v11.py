"""Check the optional HTTPS terminator using a private, short-lived loopback CA."""
from contextlib import closing
from datetime import datetime, timedelta, timezone
from http.client import HTTPSConnection
import ipaddress
import json
from pathlib import Path
import secrets
import ssl
import tempfile
import unittest

from cryptography import x509
from cryptography.hazmat.primitives import hashes, serialization
from cryptography.hazmat.primitives.asymmetric import ec
from cryptography.x509.oid import NameOID
from api.secure import create
from api.transport_tls import start_https


class Https(unittest.TestCase):
    def test_strict_config_and_tls_session(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            key = ec.generate_private_key(ec.SECP256R1())
            subject = x509.Name([x509.NameAttribute(NameOID.COMMON_NAME,"localhost")])
            now = datetime.now(timezone.utc)
            cert = (x509.CertificateBuilder().subject_name(subject).issuer_name(subject)
                    .public_key(key.public_key()).serial_number(x509.random_serial_number())
                    .not_valid_before(now-timedelta(minutes=1)).not_valid_after(now+timedelta(hours=1))
                    .add_extension(x509.SubjectAlternativeName([x509.IPAddress(ipaddress.ip_address("127.0.0.1"))]), False)
                    .sign(key,hashes.SHA256()))
            pem, private = root/"test.crt",root/"test.key"
            pem.write_bytes(cert.public_bytes(serialization.Encoding.PEM))
            private.write_bytes(key.private_bytes(serialization.Encoding.PEM,
                serialization.PrivateFormat.PKCS8,serialization.NoEncryption()))
            with create(root/"cases",secrets.token_bytes(32),secrets.token_hex(20),judge=secrets.token_hex(20)) as server:
                self.assertIsNone(start_https(server,{}))
                with self.assertRaises(ValueError):
                    start_https(server,{"UTH_TLS_CERT":str(pem)})
                opts={"UTH_TLS_CERT":str(pem),"UTH_TLS_KEY":str(private)}
                for invalid in ("-1","abc","65536","0"):
                    with self.assertRaises(ValueError):
                        start_https(server,dict(opts,UTH_TLS_PORT=invalid))
                server.passwords={"judge":secrets.token_hex(12).encode()}
                listener=start_https(server,opts,port=0)
                self.assertEqual(listener.server_address[0],"127.0.0.1")
                with closing(HTTPSConnection(*listener.server_address,timeout=4)) as c:
                    with self.assertRaises(ssl.SSLCertVerificationError):
                        c.request("GET","/api/v2/health")
                ctx=ssl.create_default_context(cafile=str(pem))
                def call(path,data,session=""):
                    with closing(HTTPSConnection(*listener.server_address,context=ctx,timeout=5)) as c:
                        c.request("POST","/api/v2/"+path,json.dumps(data),
                                  {"Content-Type":"application/json","Authorization":session})
                        response=c.getresponse()
                        return response.status,json.loads(response.read() or "null")
                code,auth=call("login",dict(account="judge",password=server.passwords["judge"].decode()))
                self.assertEqual(code,200)
                token=auth["session"]
                self.assertEqual(call("sms",{"body":"Đọc mã OTP"},token)[1]["risk"],"HIGH_RISK")
                self.assertEqual(len(server.judge_vault.feed()),1)
                self.assertEqual(server.vault.feed(),[])
                self.assertEqual(call("logout",{},token)[0],204)
                self.assertEqual(call("events",{},token)[0],403)
