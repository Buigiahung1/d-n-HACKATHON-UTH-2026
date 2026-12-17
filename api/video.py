"""Local research only: DeepfakeGuard V2 by Samson Siby, Celeb-DF (v2), Li et al. CVPR 2020."""
from functools import lru_cache
from hashlib import sha256
from io import BytesIO
from pathlib import Path

import av
import cv2
import numpy as np

MODEL = Path(__file__).resolve().parents[1]/"research/audio-cache/video-guard-v2/deepfakeguard_v2.onnx"
DIGEST = "87facafa6ff2752f9e4d463ee22a43c369efa7e247eb627886f2b42c50ee9212"


@lru_cache(maxsize=1)
def session():
    import onnxruntime as ort
    data = MODEL.read_bytes()
    if sha256(data).hexdigest() != DIGEST:
        raise RuntimeError("Model checksum mismatch")
    options = ort.SessionOptions()
    options.intra_op_num_threads = 2
    return ort.InferenceSession(data, options, providers=["CPUExecutionProvider"])


def crop(image, detector, rejected=None):
    def reject(reason):
        if rejected is not None:
            rejected[reason] = rejected.get(reason, 0)+1
        return None
    gray = cv2.cvtColor(image, cv2.COLOR_BGR2GRAY)
    faces = detector.detectMultiScale(gray, 1.15, 5, minSize=(64,64))
    if len(faces) != 1:
        return reject("MULTIPLE" if len(faces) else "NO_FACE")
    x,y,w,h = faces[0]
    face = gray[y:y+h,x:x+w]
    if not 30 <= face.mean() <= 225:
        return reject("LIGHT")
    if cv2.Laplacian(face,cv2.CV_64F).var() < 25:
        return reject("BLUR")
    dx,dy = round(.18*w),round(.18*h)
    region = image[max(0,y-dy):y+h+dy,max(0,x-dx):x+w+dx]
    resized = cv2.resize(region, (224,224), interpolation=cv2.INTER_AREA)
    return cv2.cvtColor(resized, cv2.COLOR_BGR2RGB)


def sample(raw, rejected=None):
    if not 0 < len(raw) <= 24*2**20 or raw[4:8] != b"ftyp":
        raise ValueError("Expected MP4")
    detector = cv2.CascadeClassifier(cv2.data.haarcascades+"haarcascade_frontalface_default.xml")
    options = {"enable_drefs":"0","use_absolute_path":"0","protocol_whitelist":"pipe"}
    with av.open(BytesIO(raw), format="mov", options=options) as movie:
        if len(movie.streams.video)!=1 or not movie.duration or not 0 < movie.duration <= 30*av.time_base:
            raise ValueError("Expected one short video")
        stream = movie.streams.video[0]
        if stream.codec_context.name not in ("h264","mpeg4","hevc") or not 1 <= stream.frames <= 900:
            raise ValueError("Unsupported codec or length")
        stream.codec_context.thread_count = 2
        if not 0 < stream.width*stream.height <= 1920*1080:
            raise ValueError("Unsupported dimensions")
        selected = set(np.linspace(0,stream.frames-1,min(12,stream.frames),dtype=int))
        faces = []
        count = 0
        for count,frame in enumerate(movie.decode(stream),1):
            if count > stream.frames or frame.width*frame.height > 1920*1080 or frame.is_corrupt:
                raise ValueError("Invalid frames")
            if count-1 in selected:
                image = frame.to_ndarray(format="bgr24")
                # PyAV exposes the display rotation in counterclockwise degrees.
                rotation = getattr(frame, "rotation", 0) or 0
                if rotation % 90 == 0 and rotation % 360:
                    image = np.ascontiguousarray(np.rot90(image, int(rotation//90)))
                face = crop(image, detector, rejected)
                if face is not None:
                    faces.append(face)
        if count != stream.frames:
            raise ValueError("Incomplete clip")
    return len(selected), faces


def temporal_check(faces):
    """Exact freeze flag, not proof of a live person or an identity."""
    if len(faces) < 3:
        return "INSUFFICIENT"
    if all(np.array_equal(faces[0], face) for face in faces[1:]):
        return "STATIC"
    return "UNVERIFIED"


def analyze(raw):
    try:
        rejected = {}
        sampled, faces = sample(raw, rejected)
    except av.error.FFmpegError as error:
        raise ValueError("Invalid video") from error
    info = dict(rejected=rejected, framesSampled=sampled, framesAnalyzed=0, usableFaces=len(faces),
                liveness=temporal_check(faces),
                model="DeepfakeGuard V2 by Samson Siby", assessment="Thiếu khung hình rõ, chỉ có một mặt.")
    result = dict(risk="INSUFFICIENT_DATA", evidence=["VIDEO_QUALITY"], video=info,
                  action="Xác minh qua kênh độc lập. Không dùng điểm video để kết luận danh tính.")
    if len(faces) < max(3,(sampled+1)//2):
        return result
    batch = np.stack(faces).astype(np.float32)
    try:
        # ONNX Runtime exposes several native exception types, including on session creation.
        outputs = session().run(["output_0"], {"input":batch})
    except Exception:
        info["assessment"] = "Mô hình video chưa sẵn sàng. Chưa thể đánh giá."
        result["evidence"] = ["VIDEO_UNAVAILABLE"]
        return result
    output = outputs[0] if isinstance(outputs,(list,tuple)) and len(outputs)==1 else None
    if (not isinstance(output,np.ndarray) or output.shape!=(len(faces),1)
            or output.dtype.kind!="f" or not np.isfinite(output).all()
            or not np.all((output>=0)&(output<=1))):
        info["assessment"] = "Đầu ra mô hình không hợp lệ."
        result["evidence"] = ["VIDEO_INVALID_OUTPUT"]
        return result
    scores = 1-output[:,0]
    info.update(framesAnalyzed=len(scores), medianSpoof=float(np.median(scores)),
                meanAdjacentChange=float(np.abs(np.diff(scores)).mean()))
    if scores.min() < .5 <= scores.max():
        info["assessment"] = "Tín hiệu không nhất quán giữa các khung hình."
        result["evidence"] = ["VIDEO_DISAGREEMENT"]
    elif info["medianSpoof"] >= .5:
        info["assessment"] = "Có dấu hiệu thay mặt, cần kiểm tra lại."
        result.update(risk="REVIEW", evidence=["VIDEO_SIGNAL"])
    elif info["liveness"] == "STATIC":
        info["assessment"] = "Các ảnh khuôn mặt mẫu giống hệt nhau. Không đủ dữ kiện về chuyển động."
        result["evidence"] = ["VIDEO_STATIC"]
    else:
        info["assessment"] = "Chưa thấy tín hiệu thay mặt nhất quán; chưa xác thực video."
        result["evidence"] = []
    return result
