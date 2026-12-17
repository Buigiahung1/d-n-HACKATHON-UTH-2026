"""Render exclusively from aggregate prelocked VN results, no model access."""
import json
from pathlib import Path

import matplotlib
matplotlib.use("Agg")
import matplotlib.pyplot as plt
import numpy as np

ROOT=Path(__file__).resolve().parent


def render():
    run=json.loads((ROOT/"selective-v8.json").read_text(encoding="utf8"))["all"]
    names=("clean","snr20","ulaw","short")
    titles=("Sạch","20 dB","μ-law","≤ 1 giây")
    colors=("#32558b","#007464","#b35423")
    fig,(a,b)=plt.subplots(1,2,figsize=(14,6.6))
    fig.subplots_adjust(left=.07,right=.975,bottom=.22,top=.75,wspace=.25)
    fig.text(.045,.92,"Giọng giả  /  Đánh đổi khi từ chối kết luận",fontsize=21,weight="bold",color="#102e47")
    fig.text(.045,.855,f"VoiceSpoof-VN cm.dev   •   {run['n']} đoạn, {run['speakers']} ID   •   So sánh nội bộ, không phải kiểm định ngoài",fontsize=13,color="#324e63")
    x=np.arange(4)
    for i,version in enumerate(("v6","v7")):
        y=[run[m][version]["all"]["metrics"]["auc"] for m in names]
        bars=a.bar(x+(i-.5)*.38,y,.37,label=version.upper(),color=colors[i])
        a.bar_label(bars,fmt="%.3f",padding=4,fontsize=10)
    a.set_xticks(x,titles)
    a.set_title("AUC trên cùng đoạn âm thanh",loc="left",weight="bold",fontsize=14)
    for i,(field,label) in enumerate((("coverage","Bao phủ"),("error","Lỗi khi giữ"),("positive_capture","Phát hiện / toàn bộ giả"))):
        y=[run["snr20"]["v7"][key][field] for key in ("all","quality","margin","combined")]
        bars=b.bar(x+(i-1)*.28,y,.27,label=label,color=colors[i])
        b.bar_label(bars,labels=[f"{t:.0%}" for t in y],padding=4,fontsize=9)
    b.set_xticks(x,["Không lọc","Chất lượng","Biên điểm","Cả hai"])
    b.set_title("V7 với nhiễu 20 dB",loc="left",weight="bold",fontsize=14)
    for ax in (a,b):
        ax.set_ylim(0,1.13)
        ax.set_yticks(np.arange(0,1.01,.2))
        ax.set_axisbelow(True)
        ax.grid(axis="y",color="#dfebf4")
        ax.tick_params(length=0,pad=7,labelcolor="#304b65")
        ax.spines[:].set_visible(False)
        ax.legend(loc="upper center",bbox_to_anchor=(.5,-.12),ncol=3,frameon=False,fontsize=10)
    fig.text(.045,.035,"Biên điểm: từ chối nếu |điểm − 0,5| < 0,1. Lỗi tính trên các đoạn giữ lại. Đoạn bị từ chối không được tính là phát hiện đúng.",fontsize=11,color="#324e63")
    with (ROOT/"selective-v8.png").open("xb") as f:
        fig.savefig(f,format="png",dpi=140)
    plt.close(fig)


if __name__=="__main__":
    render()
