"""Read-only diagnostics using saved VN dev predictions and locked reports."""
import json
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np
from sklearn.metrics import precision_recall_curve, roc_curve

ROOT = Path(__file__).resolve().parent


def report(name):
    return json.loads((ROOT / name).read_text(encoding="utf-8"))


def draw():
    studies = report("robust-results.json")
    diagnostic = report("external-asv.json")
    scores = np.load(ROOT / "audio-cache/robust-scores.npz", allow_pickle=False)
    labels = scores["y"]
    figure, axes = plt.subplots(3, 3, figsize=(15, 12), layout="constrained")
    roc, pr, cm, loss, eer, noise, cross, ablation, latency = axes.flat
    for name, color in (("baseline","#356896"), ("boost","#007962")):
        p = scores[name][:,0]
        fpr,tpr,_ = roc_curve(labels,p)
        precision,recall,_ = precision_recall_curve(labels,p)
        roc.plot(fpr,tpr,color=color,label=name)
        pr.plot(recall,precision,color=color,label=name)
        conditions = ["snr10","snr20","snr30","clean"]
        noise.plot(["10","20","30","Sạch"],[studies[name][k]["prf"][1] for k in conditions],
                   marker="o",color=color,label=name)
    for axis in (roc,pr,noise):
        axis.legend()
        axis.set_ylim(0,1.05)
    roc.set(title="ROC · VN dev",xlabel="FPR",ylabel="TPR")
    pr.set(title="Precision–Recall · VN dev",xlabel="Recall",ylabel="Precision")
    noise.set(title="Recall theo SNR · VN dev",xlabel="SNR (dB)",ylabel="Recall")
    matrix = np.asarray(studies["boost"]["clean"]["cm"])
    cm.imshow(matrix,cmap="Blues")
    for (i,j),count in np.ndenumerate(matrix):
        cm.text(j,i,str(count),ha="center",va="center",color="white" if count>matrix.max()/2 else "black")
    cm.set(title="Boost · VN dev sạch",xlabel="Dự đoán",ylabel="Nhãn")
    cm.set_xticks([0,1],["Thật","Giả"])
    cm.set_yticks([0,1],["Thật","Giả"])
    epoch,train,dev = np.array(report("wav-study.json")["curve"]).T
    loss.plot(epoch,train,label="Train")
    loss.plot(epoch,dev,label="Dev")
    loss.legend()
    loss.set(title="Wav2Vec2 · BCE",xlabel="Epoch")
    eer.bar(["LFCC","Boost","Wav"],[studies["baseline"]["clean"]["eer"],
            studies["boost"]["clean"]["eer"],report("wav-study.json")["eer"]])
    eer.set(title="EER · VN dev sạch",ylim=(0,.35))
    matched = report("matched-results.json")
    for offset,values,label in [
        (-.18,[studies["baseline"]["clean"]["auc"],matched["clean"]["auc"]],"VN dev"),
        (.18,[diagnostic[key]["clean"]["auc"] for key in ("lfcc-v1","matched-lfcc")],"LA dev chẩn đoán")]:
        cross.bar(np.arange(2)+offset,values,.36,label=label)
    cross.set_xticks([0,1],["LFCC","Matched"])
    cross.set(title="ROC-AUC · chỉ train VN",ylim=(0,1.25))
    cross.legend(ncol=2,fontsize=8)
    ablation.barh(list(studies),[v["clean"]["auc"] for v in studies.values()])
    ablation.set(title="Ablation · AUC VN dev",xlim=(0,1))
    times = report("sms-study.json")["latency_ms"]
    for offset,i in ((-.18,0),(.18,1)):
        latency.bar(np.arange(len(times))+offset,[v[i] for v in times.values()],.36,label=("P50","P95")[i])
    latency.set_xticks(range(len(times)),list(times))
    latency.set(title="SMS validation · ms")
    latency.legend()
    figure.suptitle("AntiScam UTH · Thực nghiệm phát triển, không phải test cuối",fontsize=16)
    with (ROOT/"evidence-v3.png").open("xb") as output:
        figure.savefig(output,format="png",dpi=140)


if __name__ == "__main__":
    draw()
