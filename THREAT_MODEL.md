> **Mốc ban đầu** — xem [kết quả cập nhật](research/PHASES.md), [API và vận hành](research/OPERATIONS.md), [kiểm thử](research/checkpoints.md) trước khi sử dụng số liệu hoặc trả lời phản biện.

Caller không tin cậy → HTTP → scorer và static. Rủi ro: history giả, payload lớn, lộ SMS qua log, tải file ngoài UI. Không lưu hội thoại trong v2. Trước public cần auth, quota, TLS, giới hạn origin, timeout, kiểm soát symlink và consent.
