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
    # Bound OCR without letting a long image push the QR payload out of view.
    content = (qr[:4096]+"\n"+text)[:16000]
    result = assess(content)
    add_context_evidence(result,content)
    if qr:
        result["evidence"].append("QR_CONTENT")
    if text:
        result["evidence"].append("OCR_TEXT")
    if result["risk"]=="LOW_RISK":
        result["risk"] = "REVIEW" if qr else "INSUFFICIENT_DATA"
    return result
