"""One-shot stdin bridge for the authenticated Go bot (no network or history)."""
import json
import sys
from api.server import assess

if __name__=="__main__":
    text=json.loads(sys.stdin.buffer.read(65537))["text"]
    if not isinstance(text,str) or not 0<len(text)<=16000:
        raise ValueError("Invalid message")
    result=assess(text)
    print(json.dumps({"Reply":result["risk"]+": "+result["action"]}))
