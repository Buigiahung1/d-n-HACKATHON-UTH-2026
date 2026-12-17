"""Plot aggregate evidence only. Never refit or access audio."""
import json
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

ROOT = Path(__file__).resolve().parent


def load(name):
    return json.loads((ROOT/name).read_text(encoding="utf-8"))


def draw():
    v4,v5,v6 = map(load,("domains-v4.json","experts-v5.json","noise-experts-v6.json"))
    if len({v["threshold"] for v in (v4,v5,v6)})!=1 or v4["script"]!=v5["prior"]:
        raise ValueError("Incompatible comparisons")
    colors = ["#51627b","#00866f","#b64c25"]
    modes = ["clean","snr20","ulaw","rate"]
    x = np.arange(len(modes))
    fig,axes = plt.subplots(2,2,figsize=(13,8))
    fig.subplots_adjust(top=.82,bottom=.13,left=.08,right=.97,hspace=.38,wspace=.18)
    for col,domain in enumerate(("VN","LA")):
        rows = v4[domain]["probe"]["attacks"]
        n = sum(rows[k] for k in ("-","A05","A06"))
        groups = v4[domain]["probe"]["speakers"]
        for i,metric in enumerate(("auc","fpr")):
            ax = axes[i,col]
            for j,(name,color) in enumerate(zip(("V4 · Trộn","V5 · Định tuyến","V6 · Thêm nhiễu"),colors)):
                vals = []
                for mode in modes:
                    old = v5[domain]["unseen"][mode]["routed"]
                    if old["auc"] != v6[domain][mode]["v5_auc"]:
                        raise ValueError("Mismatched V5 reference")
                    vals.append([v4[domain]["unseen"][mode]["mix"],old,v6[domain][mode]["metrics"]][j][metric])
                bars = ax.bar(x+(j-1)*.27,vals,.245,label=name,color=color)
                ax.bar_label(bars,fmt="%.2f",padding=2,fontsize=8)
            ax.set(ylim=(0,1.12),yticks=[0,.25,.5,.75,1],xticks=x,
                   xticklabels=["Sạch","20 dB","μ-law","8 → 16 kHz"])
            ax.spines[["top","right"]].set_visible(False)
            if i==0:
                ax.axhline(.5,color="#aaa",ls="--",zorder=0)
                ax.set_title(f"{domain} · {n} đoạn / tối đa {groups} người nói",weight="bold")
            if col==0:
                ax.set_ylabel("ROC-AUC ↑" if i==0 else "Báo giả FPR ↓")
    fig.suptitle("Giữ lại người nói và nhóm A05/A06 trong dữ liệu train",fontsize=18,weight="bold")
    fig.legend(*axes[0,0].get_legend_handles_labels(),loc="upper center",bbox_to_anchor=(.5,.93),ncol=3,frameon=False)
    fig.text(.5,.045,"Phân tích phát triển · Ngưỡng 0,5 · Cả hai nguồn đều tham gia huấn luyện, không phải đánh giá trên nguồn mới.",ha="center")
    with (ROOT/"domain-evidence-v6.png").open("xb") as out:
        fig.savefig(out,format="png",dpi=125)
    plt.close(fig)


if __name__=="__main__":
    draw()
