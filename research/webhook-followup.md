# 17/12 — Thử ngưỡng tự checkpoint WAL

**Kết luận: chưa chứng minh SLA trên máy đích.** Không thay cấu hình dịch vụ. Ở đối chứng hai worker, p95 của commit đạt 94,23 / 100,27 / 128,66 ms, riêng lượt cuối spool p95 6,93 ms. Mỗi lượt chỉ cần 51–52 commit cho 100 job, nên tăng thời gian chờ gom không xử lý được đuôi flush. Đã thử ngưỡng tự checkpoint 2.000 thay vì 1.000 trang để giảm số lượt ghi trả về DB trên đường xử lý; giữ SQLite WAL, synchronous=2 (FULL), kích thước trang 4.096, ACK sau commit và HMAC thật.

**Khác biệt fixture:** sandbox không chạy được SetWebhookSecret qua DPAPI ([lỗi](webhook-followup.profile.log)). Khi chạy riêng với --fixture-crypto, Go -overlay chỉ thay bảo vệ bí mật fixture bằng AES-GCM khóa ngẫu nhiên theo tiến trình, không dùng plaintext, không thay xác thực hay assertion gốc. Không làm điều này với cấu hình thật. Khác chi phí DPAPI nên không so tuyệt đối với V7. Bài đo trực tiếp Messenger Handle, PNG nhỏ, tải vòng kín 10 yêu cầu/liên hệ, nearest rank, không gồm mạng, Zalo live hoặc AI.

| Tải / worker | p95 1 worker (ms) | p95 2 worker (ms) | Job, lỗi |
|---|---|---|---|
| [Đối chứng 1.000, 3×100](webhook-followup.control.log) | 42,69 / 77,56 / 67,48 | 97,67 / 102,70 / 142,59 | 600/600, 0 |
| [Ứng viên 2.000, 3×100](webhook-followup.wal2000.log) | 50,42 / 41,42 / 54,75 | 50,49 / 65,43 / 55,37 | 600/600, 0 |
| [Ứng viên 2.000, 300](webhook-followup.sustained.log) | 52,46 | 53,40 | 600/600, 0 |
| [Đối chứng 1.000, 300](webhook-followup.sustained-control.log) | 60,44 | 70,18 | 600/600, 0 |

Kiểm đếm đối chứng 3×100 theo số outbox như gốc. Ba dòng còn lại kiểm tra thêm ID đầu vào phân biệt nối đúng message và payload outbox. 7 kiểm thử hồi quy đạt trong overlay đối chứng: cô lập lỗi, không ACK khi commit lỗi, rollback panic, đếm đồng thời, rollback/retry/duplicate, từ chối chữ ký sai, gate gốc p95 54,59 ms <100. Các bài 100 giữ nguyên 10 liên hệ; thí nghiệm 300 có 30 liên hệ, không sửa giới hạn chống spam.

**Phản chứng:** [pilot đầu](webhook-followup.fixture-base.log) 2 worker p95 88,70 ms. [Pilot thay page_size](webhook-followup.p2048.log) thực tế vẫn 4.096 byte và trigger 2.000; 2 worker 56,60 / 61,94 / **84,72** ms. Không kể là thử nghiệm trang 2 KiB. Đợt 100 ứng viên chưa chạm ngưỡng WAL (4,77–7,90 MB), nên đo thêm đợt 300: WAL sau chạy ~8,26 MB thay vì ~4,19 MB; riêng 2 worker thông lượng 58,03 thay vì 59,88 yêu cầu/s. Các lượt không xen kẽ ngẫu nhiên và tải nền biến thiên; chưa đủ lý do đổi mặc định cho toàn DB. Cần xác nhận theo cặp trên máy có DPAPI, cả tải dài và nền bận.

Tái lập từ root bằng .venv/Scripts/python.exe -B research/profile_webhook.py --count 3 --verify, sau đó thêm --checkpoint-pages 2000. Đo dài bằng --sustained thay --count 3. Chỉ bổ sung --fixture-crypto nếu cần thí nghiệm riêng không có DPAPI. [Mã đo](profile_webhook.py).
