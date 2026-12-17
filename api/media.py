from io import BytesIO
from api.server import assess
from api.campaign import add_context_evidence


def analyze_image(raw):
    from PIL import Image
    import cv2
    import numpy as np
    from api.voice import ROOT
    with Image.open(BytesIO(raw),formats=("PNG","JPEG")) as img:
        if img.width*img.height>4000000 or max(img.size)>4096:
            raise ValueError("Image too large")
        gray = img.convert("L")
    qr,_,_ = cv2.QRCodeDetector().detectAndDecode(np.asarray(gray))
    try:
        import tesserocr
        with tesserocr.PyTessBaseAPI(path=str(ROOT/"audio-cache"),lang="vie",psm=6) as engine:
            engine.SetImage(gray)
            text = engine.GetUTF8Text().strip()
    except (ImportError,RuntimeError):
        text = ""
    return combine_image(qr,text)


def combine_image(qr,text):
    # Never form an instruction (or an OTP token) across independent channels.
    qr = qr[:4096]
    text = text[:16000-len(qr)]
    parts = []
    for content,source in ((qr,"QR_CONTENT"),(text,"OCR_TEXT")):
        if content:
            part = assess(content)
            add_context_evidence(part,content)
            part["evidence"].append(source)
            parts.append(part)
    if not parts:
        return assess("")
    priority = {"LOW_RISK":0,"INSUFFICIENT_DATA":1,"REVIEW":2,"HIGH_RISK":3}
    result = max(parts,key=lambda part:priority[part["risk"]]).copy()
    result["evidence"] = sorted({code for part in parts for code in part["evidence"]})
    if any(part["isSpam"] for part in parts):
        result["isSpam"] = True
    elif any(part["isSpam"] is None for part in parts):
        result["isSpam"] = None
    if result["risk"]=="LOW_RISK":
        result["risk"] = "REVIEW" if qr else "INSUFFICIENT_DATA"
    return result
