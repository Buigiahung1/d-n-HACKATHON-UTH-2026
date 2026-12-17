> **Mốc ban đầu** — xem [kết quả cập nhật](research/PHASES.md), [API và vận hành](research/OPERATIONS.md), [kiểm thử](research/checkpoints.md) trước khi sử dụng số liệu hoặc trả lời phản biện.

# Luật có giảm bỏ sót mà không tăng cảnh báo nhầm?
Validation hỗn hợp, không history. Dương hybrid = REVIEW hoặc HIGH; rule = OTP_REQUEST, TRANSFER hoặc LINK_UNVERIFIED (không bao gồm mọi fallback). Không phải ablation thuần của context.

|Nhánh|TN FP FN TP|P|R|F1|FPR|FNR|
|---|---|---|---|---|---|---|
|ML|316 12 1 118|.9077|.9916|.9478|.0366|.0084|
|Rule|174 154 49 70|.3125|.5882|.4082|.4695|.4118|
|Hybrid|151 177 0 119|.402|1|.5735|.5396|0|

```mermaid
xychart-beta
 title "Dương tính giả / 328"
 x-axis [ML, Rule, Hybrid]
 y-axis "FP" 0 --> 200
 bar [12,154,177]
```
Không ủng hộ giả thuyết ở ngưỡng này. Cần tách review khỏi block, phân tích lỗi theo nhóm URL và OTP. P50/P95 assess 1.607/4.921 ms lần cuối (447 lượt, không HTTP); lần đầu 0.277/0.588, không suy ra SLA.
