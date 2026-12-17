"""Paired AUC, recall and false alarms on existing development partitions."""
import json
from pathlib import Path
import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

ROOT = Path(__file__).resolve().parent


def render():
    report = json.loads((ROOT/"routed-v7.json").read_text(encoding="utf8"))
    rows = [(d,m) for d in ("VN","LA") for m in ("clean","snr20","ulaw","rate")]
    labels = ["Sạch","Nhiễu 20 dB","μ-law","8 → 16 kHz"]*2
    fig,axes = plt.subplots(1,3,figsize=(13,6.8),sharey=True)
    fig.subplots_adjust(left=.17,right=.975,top=.78,bottom=.18,wspace=.18)
    fig.text(.04,.92,"Giọng giả  /  Đối chứng đặc trưng âm học",fontsize=21,weight="bold",color="#122b41")
    fig.text(.04,.86,"Cùng dữ liệu train, người nói giữ lại và mã A05/A06  •  Ngưỡng 0,5  •  Không phải test ngoài",fontsize=12,color="#37556a")
    for ax,key,title in zip(axes,("auc","recall","fpr"),("ROC-AUC  ↑","Recall  ↑","Tỷ lệ báo giả  ↓")):
        old,new = [np.array([report[v][d][m]["metrics"][key] for d,m in rows]) for v in ("v6","v7")]
        y = np.arange(len(rows))
        ax.axhspan(3.5,7.5,color="#eef5fa")
        ax.hlines(y,old,new,color="#9ab0c3",linewidth=2)
        ax.scatter(old,y,s=56,color="#9b4b14",label="V6 • LFCC",zorder=3)
        ax.scatter(new,y,s=46,marker="D",color="#057975",label="V7 • LFCC + phổ + pha",zorder=4)
        for j,value in enumerate(new):
            ax.text(1.03,j,f"{value:.3f}",va="center",ha="left",color="#04615d",fontsize=10)
        ax.set_title(title,loc="left",color="#122b41",weight="bold",fontsize=13)
        ax.set(xlim=(-.04,1.30),ylim=(7.55,-.55),xticks=[0,.25,.5,.75,1])
        ax.set_yticks(y,labels=[f"{d}  ·  {label}" for (d,_),label in zip(rows,labels)])
        ax.spines[:].set_visible(False)
        ax.tick_params(length=0,pad=6,labelcolor="#37556a")
        ax.grid(axis="x",color="#d4e2ea",linewidth=.7)
    fig.legend(*axes[0].get_legend_handles_labels(),loc="lower left",bbox_to_anchor=(.03,.06),ncol=2,frameon=False)
    fig.text(.04,.035,"VN: 500 thật / 92 giả    •    LA: 500 thật / 500 giả, chỉ 5 người nói    •    Nhãn số là kết quả V7.",color="#37556a",fontsize=10)
    with (ROOT/"domain-evidence-v7.png").open("xb") as out:
        fig.savefig(out,format="png",dpi=160)
    plt.close(fig)


if __name__=="__main__":
    render()
