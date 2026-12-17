> **Mốc ban đầu** — xem [kết quả cập nhật](research/PHASES.md), [API và vận hành](research/OPERATIONS.md), [kiểm thử](research/checkpoints.md) trước khi sử dụng số liệu hoặc trả lời phản biện.

# Phạm vi tích hợp
```mermaid
flowchart LR
  iOS --> v1 --> SMS[group_cv_v1]
  Client --> v2
  v2 --> SMS
  v2 --> Rules[Unicode + history]
  SMS --> Decision
  Rules --> Decision
```
api/server.py: scorer và policy; api/combined_server.py: static ios; model/group_cv_v1: weights; app: Android; zalo-integration: bot riêng chưa nối v2. Audit nền: research/00_full_system_audit.md.
