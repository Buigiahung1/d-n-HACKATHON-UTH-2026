import hashlib
import io
import json
import unittest
import zipfile
import numpy as np
import soundfile as sf
from api.voice import ROOT,BUNDLE,analyze_audio,decode,score
from api.train_voice import metrics


class Audio(unittest.TestCase):
    def test_silence(self):
        buf = io.BytesIO()
        sf.write(buf,np.zeros(16000),16000,format="WAV")
        with self.assertRaises(ValueError):
            analyze_audio(buf.getvalue())

    @unittest.skipUnless((ROOT/"VoiceSpoof-VN.zip").exists(),"research data not installed")
    def test_reproduce(self):
        rows = json.loads((ROOT/"voice-study.json").read_text())["manifest"]
        train,dev = [[r for r in rows if r[4]==part] for part in ("train","dev")]
        for index in (0,1,5):
            self.assertFalse(set(r[index] for r in train) & set(r[index] for r in dev))
        model = json.loads(BUNDLE.read_text())
        predictions = []
        with zipfile.ZipFile(ROOT/"VoiceSpoof-VN.zip") as z:
            for key,speaker,attack,label,part,digest in dev:
                raw = z.read("LA/ASVspoof2019_LA_train/flac/"+key+".flac")
                x = decode(raw)
                self.assertEqual(hashlib.sha256(x[:64000].tobytes()).hexdigest(),digest)
                predictions.append(score(x,model))
        result = metrics([int(r[3]=="spoof") for r in dev],np.array(predictions),model["threshold"])
        self.assertEqual(result["cm"],[[236,64],[64,236]])
        if (ROOT/"audio-cache/whisper/model.bin").exists():
            data = analyze_audio(raw)
            self.assertNotIn("LFCC_UNAVAILABLE",data["evidence"])
            self.assertNotEqual(data["risk"],"LOW_RISK")
