# V11 · WAL opt-in và thời gian xử lý webhook

**DONE cấu hình và tính toàn vẹn fixture; FAILED độ trễ ổn định. Không bật 2000 mặc định.** Đo 17/12/2026 08:51–08:54 UTC+7 trên E, GOMAXPROCS=1, emulator chạy nền. Không đo DPAPI thật hoặc kết nối Internet.

[Open](../zalo-integration/AntiScamUTH-Zalo/go/internal/store/db.go) chỉ nhận UTH_WAL_CHECKPOINT_PAGES là 1000 hoặc 2000; khi không có biến, giữ DSN nguyên gốc. Giá trị rỗng hay sai bị từ chối trước khi tạo thư mục. Thay đổi áp dụng lúc mở DB, không phải cờ thay nóng. Muốn hoàn nguyên hãy bỏ biến môi trường rồi mở lại. [Test không overlay](../zalo-integration/AntiScamUTH-Zalo/go/internal/store/wal_checkpoint_v11_test.go) ban đầu trượt cả hai, sau vá đạt 2/2: giữ đồng thời bốn kết nối riêng ở cả ba chế độ, kiểm WAL + FULL + foreign_keys + checkpoint, từ chối 6 đầu vào sai.

## Kiểm thử ngưỡng cũ, mỗi biến thể 100 yêu cầu

[Profiler](profile_webhook.py) dùng môi trường thật, **không overlay DSN**. Go overlay chỉ đo từng giai đoạn, kiểm số job và thay DPAPI bằng AES-GCM tạm thời trong test. Giữ chữ ký webhook, xác nhận sau commit, kiểm rollback và ngưỡng 100 ms. Hai lượt --verify đều trả mã 1: đạt 8/9 test cấp cao mỗi lượt, riêng TestWebhookMediaPathP95Under100ms trượt.

| Trang | P50 ms | P95 ms | P99 ms | Max ms |
|---:|---:|---:|---:|---:|
| 1000 | 28,7199 | 129,6114 | 589,3305 | 650,9860 |
| 2000 | 38,1212 | 140,2898 | 193,0095 | 200,5892 |

## Tải chẩn đoán riêng, không thay thế --verify

Do --verify dừng ngay khi test trượt, chạy riêng AB / BA / AB, mỗi lượt fixture mới, lần lượt 1 rồi 2 worker; 10 contact × 10 yêu cầu, page size 4096. Mỗi hàng kiểm đúng 100 job ứng với 100 ID thông điệp riêng biệt. P95 chờ và commit đo trên tập khác nhau, không cộng các phân vị.

| Lượt | Trang | Worker | P50 | P95 | P99 | req/s | Lỗi | Job | P95 chờ | P95 commit | WAL byte cuối |
|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| 1 | 1000 | 1 | 30.2468ms | 58.3192ms | 113.7628ms | 28.98 | 0/100 | 100 | 0s | 47.4263ms | 4120032 |
| 1 | 1000 | 2 | 47.69ms | 159.9668ms | 434.9404ms | 30.50 | 0/100 | 100 | 104.8738ms | 93.1996ms | 4124152 |
| 2 | 2000 | 1 | 31.932ms | 61.7206ms | 144.8846ms | 27.10 | 0/100 | 100 | 0s | 51.9377ms | 7898072 |
| 2 | 2000 | 2 | 39.4342ms | 90.3054ms | 179.2235ms | 39.97 | 0/100 | 100 | 75.8415ms | 48.326ms | 5792752 |
| 3 | 2000 | 1 | 30.3892ms | 55.108ms | 69.3064ms | 29.62 | 0/100 | 100 | 0s | 43.6286ms | 7898072 |
| 3 | 2000 | 2 | 43.0586ms | 111.0241ms | 256.5254ms | 37.02 | 0/100 | 100 | 80.7796ms | 74.4661ms | 5854552 |
| 4 | 1000 | 1 | 31.0846ms | 56.2578ms | 102.5472ms | 28.80 | 0/100 | 100 | 0s | 48.3489ms | 4120032 |
| 4 | 1000 | 2 | 41.1156ms | 104.115ms | 286.319ms | 37.25 | 0/100 | 100 | 79.4726ms | 91.1624ms | 4124152 |
| 5 | 1000 | 1 | 34.7132ms | 63.5372ms | 113.6753ms | 25.61 | 0/100 | 100 | 0s | 50.4554ms | 4120032 |
| 5 | 1000 | 2 | 41.5645ms | 126.1287ms | 277.9598ms | 35.57 | 0/100 | 100 | 89.9786ms | 86.5123ms | 4128272 |
| 6 | 2000 | 1 | 30.7329ms | 49.7427ms | 61.0753ms | 30.64 | 0/100 | 100 | 0s | 39.3019ms | 7898072 |
| 6 | 2000 | 2 | 39ms | 75.5513ms | 91.9647ms | 43.23 | 0/100 | 100 | 72.3759ms | 52.6536ms | 5788632 |

1.200/1.200 job, 0 lỗi. Mục tiêu P95 <80 ms: 1 worker 3/3 cho mỗi cấu hình; 2 worker 0/3 ở 1000, 1/3 ở 2000. Không đủ ổn định. WAL lớn hơn; không suy ra ưu thế lâu dài vì lượt ngắn có thể chỉ dời checkpoint. Cần đo lâu hơn trên máy đích khi được phép dùng DPAPI, không giảm FULL hay xác nhận sớm.

Tái lập từ root với PowerShell (từng lượt chạy riêng, kiểm mã thoát):

    $env:GOMAXPROCS='1'
    .venv/Scripts/python.exe -B -m research.profile_webhook --fixture-crypto --checkpoint-pages 1000 --verify
    .venv/Scripts/python.exe -B -m research.profile_webhook --fixture-crypto --checkpoint-pages 2000 --verify
    foreach ($pages in 1000,2000,2000,1000,1000,2000) {
        .venv/Scripts/python.exe -B -m research.profile_webhook --fixture-crypto --checkpoint-pages $pages
        if ($LASTEXITCODE) { throw 'Diagnostic load failed' }
    }
