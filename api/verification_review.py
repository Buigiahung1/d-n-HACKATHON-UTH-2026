"""Opt-in second opinion for adult evaluators. No evidence, URL or chat goes off-device."""
import http.client
import json
import os


# Only closed categories cross the boundary. Never interpolate a caller's free text.
SIGNALS = {
    "otp": "request to disclose an authentication code",
    "money": "payment request",
    "link_shortener": "shortened link",
    "link_ip": "numeric host",
    "link_userinfo": "misleading user information before host",
    "link_lookalike": "possible deceptive spelling",
    "link_sensitive": "link related to authentication or payment",
    "link_file": "download link",
    "link_http": "unencrypted connection",
}
PATH = "/v1beta/models/gemini-3.1-flash-lite:generateContent"


def enabled():
    # The key alone cannot prove billing status. A dedicated unbilled project must
    # be confirmed by its operator. Never reuse a general-purpose cloud key.
    return (os.environ.get("UTH_GEMINI_FREE_CONFIRMED") == "1" and
            bool(os.environ.get("UTH_GEMINI_FREE_KEY", "").strip()))


def categories(payload):
    if set(payload) != {"consent", "signals"} or payload["consent"] is not True:
        raise ValueError("Consent and categories required")
    codes = payload["signals"]
    if (not isinstance(codes, list) or not 1 <= len(codes) <= len(SIGNALS)
            or any(not isinstance(code, str) or code not in SIGNALS for code in codes)
            or len(set(codes)) != len(codes)):
        raise ValueError("Invalid categories")
    return sorted(codes)


def prioritize(codes):
    """Return at most two selected IDs. Model prose is never displayed or stored."""
    if not enabled():
        return None
    signals = {code: SIGNALS[code] for code in codes}
    prompt = ("For a fraud-prevention exercise, prioritize one or two independent checks "
              "to prevent irreversible loss. Consider how the warning signs interact. "
              "Return only a JSON array of the most urgent supplied keys, in order. "
              "Do not classify an individual or produce a risk score. Signs: " + json.dumps(signals))
    body = json.dumps({"contents": [{"parts": [{"text": prompt}]}],
                       "generationConfig": {"responseMimeType": "application/json",
                                            "maxOutputTokens": 512}}).encode()
    conn = http.client.HTTPSConnection("generativelanguage.googleapis.com", timeout=7)
    try:
        conn.request("POST", PATH, body=body, headers={
            "Content-Type": "application/json",
            "x-goog-api-key": os.environ["UTH_GEMINI_FREE_KEY"].strip(),
        })
        response = conn.getresponse()
        if response.status != 200:
            return None  # no redirects, retries or paid fallback
        raw = response.read(16385)
        if len(raw) > 16384:
            return None
        candidate = json.loads(raw)["candidates"][0]
        if candidate["finishReason"] != "STOP":
            return None
        result = json.loads(candidate["content"]["parts"][0]["text"])
        if (isinstance(result, list) and 1 <= len(result) <= 2
                and all(isinstance(code, str) and code in signals for code in result)
                and len(set(result)) == len(result)):
            return result
    except (OSError, http.client.HTTPException, ValueError, KeyError, IndexError, TypeError, RecursionError):
        pass
    finally:
        conn.close()
    return None
