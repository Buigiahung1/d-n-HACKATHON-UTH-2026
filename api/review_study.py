"""Paired analysis of frozen validation decisions and plots from real scores."""
import csv,json,time
import numpy as np
from scipy.stats import binomtest
from sklearn.metrics import roc_curve,precision_recall_curve,confusion_matrix,brier_score_loss
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
from api.voice import ROOT
from api.server import analyze_message,assess
from api.evaluate_v2 import verify
from api.robust import MODES


def read(name):
    return json.loads((ROOT/(name+".json")).read_text())


def sms():
    with (verify()/"validation.csv").open(encoding="utf8") as f:
        rows=list(csv.DictReader(f))
    y=np.array([int(r["label"]) for r in rows])
    _,g=np.unique([r["group_id"] for r in rows],return_inverse=True)
    old=read("sms-study")
    pred={name:y.copy() for name in ("ml","rule","legacy","context","weighted","stack","ml_tuned")}
    for name,i,kind,_,_ in old["errors"]:
        pred[name][i]=int(kind=="FP")
    scores=np.array([analyze_message("",r["text"])["riskScore"] for r in rows])
    assert np.array_equal(pred["ml"],scores>=.3)
    assert np.array_equal(pred["context"],[assess(r["text"])["risk"] in ("REVIEW","HIGH_RISK") for r in rows])
    n=max(g)+1
    weights=np.random.default_rng(42).multinomial(n,np.ones(n)/n,2000)
    ref=pred["ml"]
    result={}
    for name,p in pred.items():
        win=(p==y)&(ref!=y)
        lose=(p!=y)&(ref==y)
        err=(p!=y).astype(int)
        delta=err-(ref!=y)
        group_error=np.bincount(g,weights=delta)
        plus,minus=int(sum(group_error>0)),int(sum(group_error<0))
        ci=(weights@group_error)/(weights@np.bincount(g))
        tn,fp,fn,tp=confusion_matrix(y,p).ravel()
        result[name]=dict(disagree=np.flatnonzero(ref!=p).tolist(),wins=int(win.sum()),losses=int(lose.sum()),
             group_error_delta_ci=np.percentile(ci,[2.5,97.5]).tolist(),
             group_sign_p=binomtest(plus,plus+minus).pvalue if plus+minus else None,
             mcnemar_exact_p=binomtest(int(win.sum()),int(win.sum()+lose.sum())).pvalue if (win|lose).any() else None,
             cost_fp1_fn_1_5_20=[int(fp+k*fn) for k in (1,5,20)])
    result["pairs"]={a+"-"+b:int(np.sum(pred[a]!=pred[b])) for a in pred for b in pred if a<b}
    result["ml_brier"]=brier_score_loss(y,scores)
    result["reliability"]=[]
    for i in range(10):
        select=np.minimum((scores*10).astype(int),9)==i
        if select.any():
            result["reliability"].append([i,int(select.sum()),scores[select].mean(),y[select].mean()])
    (ROOT/"sms-paired.json").write_text(json.dumps(result,indent=2))


def charts():
    data=np.load(ROOT/"audio-cache"/"robust-scores.npz")
    y=data["y"]
    report=read("robust-results")
    report["matched"]=read("matched-results")
    report["matched"]["classifier_ms"]=[]
    from api.quality import tree_score
    import sqlite3
    from api.robust import CACHE
    bundle=read("matched-lfcc")
    with sqlite3.connect(CACHE) as db:
        for row, in db.execute("SELECT clean FROM features WHERE part='dev' ORDER BY rowid"):
            x=np.frombuffer(row,dtype=float)
            t=time.perf_counter_ns()
            tree_score(x,bundle)
            report["matched"]["classifier_ms"].append((time.perf_counter_ns()-t)/1e6)
    report["matched"]["classifier_ms"]=np.percentile(report["matched"]["classifier_ms"],[50,95]).tolist()
    matched=np.load(ROOT/"audio-cache"/"matched-scores.npy")
    plt.rcParams.update({"font.size":10,"axes.spines.top":False,"axes.spines.right":False})
    fig,axs=plt.subplots(3,3,figsize=(15,12),layout="constrained")
    ax=axs.ravel()
    names=["baseline","20k","boost","matched"]
    colors=["#526488","#ad5d17","#007969","#90417c"]
    for name,color in zip(names,colors):
        p=(matched if name=="matched" else data[name])[:,0]
        f,r,_=roc_curve(y,p)
        pr,rc,_=precision_recall_curve(y,p)
        ax[0].plot(f,r,label=name,color=color)
        ax[1].plot(rc,pr,color=color)
        for j,metric in [(5,"recall"),(6,"FPR")]:
            vals=[]
            for mode in ("snr10","snr20","snr30","clean"):
                (tn,fp),(fn,tp)=report[name][mode]["cm"]
                vals.append(tp/(tp+fn) if j==5 else fp/(tn+fp))
            ax[j].plot(["10","20","30","Sạch"],vals,marker="o",color=color)
            ax[j].set(xlabel="SNR (dB)",ylabel=metric,ylim=(0,1))
    ax[0].legend()
    ax[0].set(xlabel="FPR",ylabel="TPR")
    ax[1].set(xlabel="Recall",ylabel="Precision")
    for i,mode in [(2,"clean"),(8,"snr20")]:
        cm=np.array(report["boost"][mode]["cm"])
        ax[i].imshow(cm,cmap="Blues",vmin=0,vmax=300)
        for (a,b),v in np.ndenumerate(cm):
            ax[i].text(b,a,str(v),ha="center",va="center",fontsize=16,color="white" if v>150 else "black")
        ax[i].set(xticks=[0,1],yticks=[0,1],xlabel="Dự đoán",ylabel="Nhãn thật")
    for name,color in [("wav-study",colors[0]),("wav-robust",colors[2])]:
        epoch,train,val=np.array(read(name)["curve"]).T
        ax[3].plot(epoch,train,color=color,label=name+" train")
        ax[3].plot(epoch,val,color=color,ls="--",label=name+" dev")
    ax[3].legend(fontsize=8)
    ax[3].set(xlabel="Epoch",ylabel="BCE")
    ax[4].bar(names,[report[n]["clean"]["eer"]*100 for n in names],color=colors)
    ax[4].set_ylabel("EER (%)")
    ms=np.array([report[n]["classifier_ms"] for n in names])
    for i,c in enumerate(["#007969","#526488"]):
        ax[7].bar(np.arange(4)+i*.35,ms[:,i],width=.34,label=["P50","P95"][i],color=c)
    ax[7].set(xticks=np.arange(4)+.175,xticklabels=names,ylabel="ms · không gồm LFCC",yscale="log")
    ax[7].legend()
    for a,title in zip(ax,["ROC · sạch","Precision–Recall · sạch","Boost · sạch","Wav2Vec2 · loss","EER · sạch","Recall theo nhiễu","Báo nhầm theo nhiễu","Độ trễ classifier","Boost · 20 dB"]):
        a.set_title(title,loc="left",fontweight="bold")
    fig.suptitle("AntiScam UTH   /   VoiceSpoof-VN · internal dev · 600 mẫu · 0 thật / 1 giả",fontsize=16)
    fig.savefig(ROOT/"robustness.png",dpi=150)


if __name__=="__main__":
    sms()
    charts()
