"""Backend-only Zalo diagnostics and mutually exclusive local polling."""
import json
import os
import sys
import time
import secrets
import threading
from urllib.request import Request,build_opener
from api.zalo_v2 import NoRedirect, Bot, send


def call(token, method):
    polling = method == "getUpdates"
    request = Request("https://bot-api.zaloplatforms.com/bot"+token+"/"+method,
                      data=b'{"timeout":30}' if polling else b"{}",
                      headers={"Content-Type":"application/json"})
    with build_opener(NoRedirect()).open(request,timeout=35 if polling else 8) as response:
        data = json.loads(response.read(65536))
    if polling and data.get("ok") is True and "result" in data and data["result"] is None:
        return {}
    if data.get("ok") is not True or not isinstance(data.get("result"),dict):
        raise ValueError("Invalid platform response")
    return data["result"]


def connection_status():
    """Administrative diagnostic: no chat, identity, endpoint URL or token in output."""
    token=os.getenv("ZALO_BOT_TOKEN")
    if not token:
        return "unconfigured"
    try:
        if not call(token,"getMe").get("id"):
            return "unavailable"
        url=call(token,"getWebhookInfo").get("url")
        if isinstance(url,str):
            return "webhook" if url else "no_webhook"
    except Exception:
        # A transport error may include a request URL; never expose that URL.
        pass
    return "unavailable"


def probe(poll=False, ready=None, record=None):
    bot = None
    token=os.getenv("ZALO_BOT_TOKEN")
    if not token:
        return "BLOCKED: missing ZALO_BOT_TOKEN",2
    try:
        if not call(token,"getMe").get("id"):
            raise ValueError("Missing bot")
        info = call(token,"getWebhookInfo")
        if not isinstance(info.get("url"),str):
            return "BLOCKED: unknown webhook state",2
        if not poll:
            return "OK: getMe; webhook configured="+str(bool(info["url"])),0
        if info["url"]:
            return "BLOCKED: webhook already configured",2
        allowed = {x.strip() for x in os.getenv("ZALO_COMPETITION_IDS","").split(",") if x.strip()}
        if not allowed:
            return "BLOCKED: configure private demo IDs",2
        bot = Bot(secrets.token_hex(24),lambda chat,text:send(token,chat,text),
                  hosts=os.getenv("ZALO_MEDIA_HOSTS","").split(","),allowed=allowed,record=record)
        threading.Thread(target=bot.run,daemon=True).start()
        if ready:
            ready()
        failures = 0
        while failures < 3:
            try:
                update = call(token,"getUpdates")
                if update:
                    bot.accept(bot.secret,update)
                else:
                    time.sleep(1)
                failures = 0
            except Exception:
                failures += 1
                time.sleep(2**failures)
        return "BLOCKED: polling unavailable",2
    except Exception:
        pass
    finally:
        if bot is not None:
            bot.stop()
    return "FAILED: platform status not verified",1


if __name__=="__main__":
    message,status=probe("--poll" in sys.argv)
    print(message)
    sys.exit(status)
