# Phân công triển khai Anti-Scam Android — PhanTom UTH

Căn cứ bản AntiScam_SoDo_v3 (1).pdf gồm 15 trang do nhóm cung cấp. Bốn người cùng dùng hợp đồng ở trang 9 và tiêu chí nghiệm thu ở trang 14–15.

Các tên file, nhánh và mốc giờ dưới đây là đề xuất triển khai để nhóm làm song song. Giữ cấu trúc tương đương nếu repo đã có. Các mốc tính từ lúc nhóm bắt đầu thực hiện kế hoạch này, tổng ngân sách 22 giờ.

## 1. Quyền sở hữu và phụ thuộc

| Người | Sở hữu chính | Bàn giao cho người khác | Phụ thuộc |
|---|---|---|---|
| Tân | Khung Android, quyền, nhận và ghép SMS, thông báo hệ thống | Sự kiện SMS đầy đủ cho Kim; trạng thái quyền và nút mở cài đặt cho Hào | Điều phối của Kim nhận sự kiện, case_id của hồ sơ |
| Hưng | Dữ liệu train, mô hình, quy tắc và phân tích cục bộ | Hàm analyze(), bundle và báo cáo đo cho Kim; căn cứ/lời khuyên cho Hào | Hợp đồng dữ liệu và chuẩn hóa chung |
| Hào | Giao diện, lịch sử, Inbox, trạng thái, chia sẻ và thao tác xóa | Màn hình tương tác với dữ liệu mẫu, rồi nối repository và Điều phối | Tân cung cấp trạng thái quyền; Kim cung cấp API nghiệp vụ |
| Kim | Điều phối, Job/Worker, SQLite, tích hợp và kiểm thử; QR/bản tin P1 | API dùng chung, bản APK tích hợp và bảng kết quả nghiệm thu | Tân cung cấp SMS, Hưng cung cấp analyzer, Hào cung cấp UI |

P0 gồm thủ công, SMS tự động, hồ sơ, căn cứ, cảnh báo trong app, thông báo Android có điều kiện, chia sẻ và xóa. QR và bản tin là P1 sau khi luồng lõi chạy ổn.

## 2. Tân — Android, SMS và thông báo

Đọc trang 2–3, 9–11, 14. Nhánh đề xuất feature/android-sms. Tân sở hữu cấu hình build, AndroidManifest, điểm khởi động ứng dụng và module platform/. Hào sửa màn hình trong features/, Kim đăng ký Worker thông qua điểm tích hợp đã thống nhất với Tân.

| Mã việc | Chi tiết thực hiện | Bàn giao / tiêu chí xong |
|---|---|---|
| TAN01 | Dựng ứng dụng cài được trên máy Android của nhóm; ghi mẫu máy, phiên bản Android và lệnh build | Cài/mở APK được; cả nhóm chạy được khung app |
| TAN02 | Chế độ mặc định thủ công. Giải thích quyền trước khi bật tự động, xin quyền nhận SMS theo luồng trong PDF; đọc lại quyền khi app trở về foreground | Từ chối/thu hồi quyền vẫn nhập tay được; Hào nhận đúng trạng thái hiện hành |
| TAN03 | Nhận SMS mới, đọc người gửi, timestamp gốc, thông tin SIM và metadata ghép nếu có; ghép đúng thứ tự các mảnh | Một sự kiện bàn giao cho Kim chứa nội dung đầy đủ; hai OTP khác nhau không bị nhập chung |
| TAN04 | Bàn giao nhanh cho Điều phối để ghi Job trước khi finish xử lý nhận; dùng vòng đời receiver như trang 10 | Receiver không tự suy luận hoặc tự ghi kết quả phân tích; Kim có điểm gọi tiếp nhận rõ ràng |
| TAN05 | Kiểm tra quyền và kênh thông báo; tạo thông báo mở đúng case_id; dùng tag ổn định và hỗ trợ hủy | SMS high được phép thông báo thì mở đúng hồ sơ; thiếu quyền vẫn còn Inbox |
| TAN06 | Cung cấp cho Hào các hàm đọc trạng thái, yêu cầu quyền, mở cài đặt và bật/tắt; phối hợp Kim xử lý xóa/hủy thông báo | Hào dùng các hàm này từ màn hình; Tân và Kim thử bốn tổ hợp app mở/đóng × quyền thông báo bật/tắt |

File gợi ý: platform/sms/SmsReceiver.kt, SmsAssembler.kt, platform/permissions/PermissionController.kt, platform/notification/NotificationHelper.kt.

Tân bàn giao sớm một SMS mẫu cùng metadata cho Kim và Hưng. Chỉ log mã tác vụ và trạng thái; log không chứa nguyên SMS, OTP hoặc số tài khoản.

## 3. Hưng — Mô hình và bộ phân tích chống lừa đảo

Đọc trang 9, 12–15. Nhánh feature/scam-analyzer. Sở hữu analyzer/ và thư mục nghiên cứu model/; thống nhất tên assets/model/ với Tân trước khi ghi bundle.

| Mã việc | Chi tiết thực hiện | Bàn giao / tiêu chí xong |
|---|---|---|
| HUNG01 | Chốt kiểu AnalysisResult và đầu vào chuẩn hóa cùng Kim; triển khai quy tắc dự phòng trước để tích hợp | Hàm analyze() chạy ngoại tuyến, trả đúng bốn mức và căn cứ |
| HUNG02 | Xử lý yêu cầu gửi OTP, chuyển tiền/đóng phí, đe dọa khóa tài khoản, khẩn cấp và dấu hiệu URL; xét phủ định và ngữ cảnh | Phân biệt “gửi OTP cho nhân viên” với “tuyệt đối không gửi OTP” |
| HUNG03 | Chuẩn hóa Unicode NFC, xuống dòng, trim hai đầu và che giá trị riêng tư bằng nhãn; giữ cụm yêu cầu và dấu hiệu cần phân tích | Cùng văn bản dùng cùng biến đổi ở train/Python/Android; Kim gọi cùng hàm trước khi lưu |
| HUNG04 | Chuẩn bị CSV gồm text, label, scenario, source, template_id và cờ thật/mô phỏng; loại trùng, gom biến thể trước chia tập | Dataset và mô tả nguồn/số lượng thực tế; Kim giữ test độc lập |
| HUNG05 | Train TF-IDF ký tự 3–5 gram + Logistic Regression; fit từ điển/IDF trên train; chọn ngưỡng trên validation | Bundle chứa vocabulary, idf, trọng số, intercept, ngưỡng, phiên bản và mô tả cách tính |
| HUNG06 | Triển khai suy luận Kotlin, đối chiếu với Python; mô hình lỗi thì dùng quy tắc, ghi đúng engine_version | Sai số điểm mục tiêu tối đa 0,0001 trên bộ đối chiếu cố định; ghi ca lệch nhãn nếu có |
| HUNG07 | Cùng Kim đo rules-only, model-only và kết hợp trên cùng test; giữ riêng 12 ca chức năng | Bảng TP/FP/FN/TN, precision/recall/F1, độ phủ, ca sai và số mẫu thực |
| HUNG08 | Trả signals gắn evidence_id, đoạn trích thực có trong đầu vào, lời khuyên và score nếu có | Chỉ có số điện thoại chưa đối chiếu → insufficient; lỗi kỹ thuật dùng mã lỗi riêng |

File gợi ý: analyzer/TextPreprocessor.kt, ScamAnalyzer.kt, RuleEngine.kt, ModelRunner.kt, model/train.py, model/evaluate.py.

Mục tiêu 200 mẫu test trong PDF là mục tiêu đo đề xuất. Nếu chưa đủ mẫu độc lập, công bố số thực và giới hạn. Kim tạo dữ liệu kiểm tra giữ kín; Hưng dùng train/validation để sửa mô hình. Không dùng kết quả test để chỉnh ngưỡng rồi báo lại như một phép đo độc lập.

## 4. Hào — Giao diện, hồ sơ và chia sẻ

Đọc trang 4, 6, 9, 11, 13–15. Nhánh feature/app-ui. Sở hữu features/, navigation giao diện và ViewModel của màn hình. Dùng dữ liệu mẫu đúng hợp đồng ngay khi API chưa xong.

| Mã việc | Chi tiết thực hiện | Bàn giao / tiêu chí xong |
|---|---|---|
| HAO01 | Trang chủ có nhập thủ công mặc định và công tắc tự động; hiển thị tắt, thiếu quyền SMS, hoạt động, hạn chế thông báo | Dùng trạng thái quyền thật do Tân cung cấp; quay lại từ Cài đặt thì cập nhật |
| HAO02 | Nhập tin nhắn/số/link; trim, báo rỗng, cho sửa ngay hoặc hủy; nút kiểm tra có trạng thái đang chạy | Gọi submit của Kim, xử lý cả thành công và lỗi |
| HAO03 | Chi tiết kết quả: mức, tóm tắt, từng dấu hiệu/đoạn trích/lý do và bước xác minh; hiển thị dữ kiện còn thiếu | no_signal ghi “Chưa phát hiện dấu hiệu lừa đảo”; không đổi thành “An toàn” |
| HAO04 | Lịch sử và Inbox; SMS high có mục nổi bật, đang mở thì banner; caution có mục Cần xem | Không phụ thuộc quyền thông báo Android; bấm mở đúng hồ sơ, đánh dấu đã xem |
| HAO05 | Bổ sung dữ kiện trong hồ sơ đang mở; gửi case_id và expected_revision; hiển thị phiên bản và căn cứ cập nhật | Giữ mã hồ sơ; lỗi hoặc hồ sơ đã xóa có hành động phù hợp |
| HAO06 | queued/running, retry, failed và lỗi thành phần; nút thử lại, xóa hoặc quay lại | Lỗi xử lý không bị hiển thị thành một mức rủi ro |
| HAO07 | Xem trước bản chia sẻ chỉ có loại nguy cơ và lời khuyên đã làm sạch; dùng bảng chia sẻ Android | Hủy tại preview/bảng chia sẻ thì không gửi; không tự chọn hoặc gửi cho người thân |
| HAO08 | Nút xóa hồ sơ, xóa toàn bộ trong cài đặt và trạng thái rỗng | Gọi API xóa của Kim; danh sách và Inbox cập nhật sau khi xóa |
| HAO09 | Khi P1 sẵn sàng, nối màn hình chọn ảnh QR/xem trước và trang bản tin do Kim cấp dữ liệu | QR chờ xác nhận; bản tin có nhãn biên tập, nguồn và ngày |

File gợi ý: features/home/, manual_check/, case_detail/, history/, inbox/, sharing/, settings/. Hào quan sát repository; thao tác ghi đi qua Điều phối.

## 5. Kim — Điều phối, SQLite, Worker và tích hợp

Đọc trang 2–10, 13–15. Nhánh feature/integration-data. Sở hữu domain/ và data/, worker/, qr/ và bulletin/. Kim giữ bản main chạy được và tích hợp lần lượt các nhánh đã bàn giao.

| Mã việc | Chi tiết thực hiện | Bàn giao / tiêu chí xong |
|---|---|---|
| KIM01 | Chốt shared contract và repository; tạo Room/SQLite theo schema, khóa ngoại, UNIQUE và transaction | Tân/Hào có API submit và quan sát kết quả để nối ngay |
| KIM02 | Tính sms_event_key trên bản gốc trước che; dùng content_hmac chống dữ kiện dán lại trong cùng hồ sơ | Callback trùng đi vào cùng Job; hai OTP khác nhau có khóa riêng |
| KIM03 | Ghi Job trước enqueue; unique work KEEP, claim trước analyze và khóa theo sự kiện | Hai lượt trùng khi không có crash chỉ một lần gọi analyzer |
| KIM04 | Đối soát job chưa lập lịch/claim mồ côi, retry theo PDF, failed sau tối đa 3 lượt tự động | Thử dừng tiến trình tại các điểm trang 14; ghi kết quả phục hồi thực |
| KIM05 | Một commit ghi hồ sơ, dữ kiện, kết quả, bước xác minh, Inbox và Job done; sau commit yêu cầu Tân phát thông báo | Một hồ sơ/kết quả công bố cho sự kiện; SQLite lỗi không để kết quả dở dang |
| KIM06 | Bổ sung dữ kiện mới, giữ kết quả cũ, tổng hợp theo thứ tự high → caution → no_signal → insufficient; kiểm tra revision | Hai cập nhật không mất dữ kiện; dán trùng trong hồ sơ không tăng revision |
| KIM07 | Xóa/cascade/hủy công việc và thông báo cùng Tân; dọn hồ sơ 30 ngày, job chưa xong 24 giờ | Worker cũ không dựng lại dữ liệu đã xóa; có kiểm tra hạn trước dùng |
| KIM08 | Cùng Hưng giữ test và đo model; phối hợp toàn nhóm chạy checklist và đóng gói APK | Bảng kết quả thực tế, APK và kịch bản demo |
| KIM09 | P1 đọc QR từ ảnh, cung cấp dữ kiện đã giải mã cho Hào xác nhận | Không tự mở URL/giao dịch; dữ kiện xác nhận đi qua submit |
| KIM10 | P1 nạp JSON bản tin theo phiên bản, upsert theo bulletin_id | Nguồn/ngày/nhãn biên tập; quá 30 ngày hiện có thể đã cũ |

File gợi ý: domain/AnalysisCoordinator.kt, shared/AnalysisContracts.kt, data/local/, data/repository/, worker/SmsAnalysisWorker.kt, qr/QrDecoder.kt, bulletin/BulletinSeeder.kt.

Kim ưu tiên KIM01–08. QR/bản tin triển khai khi bản tích hợp lõi đã chạy; Hào hỗ trợ giao diện P1 và Tân hỗ trợ lỗi build để Kim giữ thời gian tích hợp.

## 6. Hợp đồng cả nhóm khóa trước khi code

| Giao tiếp | Người viết → người dùng | Quy ước |
|---|---|---|
| Sự kiện SMS | Tân → Kim | Nội dung gốc trong bộ nhớ + sender, timestamp gốc, SIM/mã ghép nếu có. Kim tính khóa trước che rồi lưu Job chỉ chứa dữ liệu đã che. |
| Chuẩn hóa | Hưng → Kim | Cùng một phép NFC/trim/che; lưu và phân tích chính bản đã chuẩn hóa. |
| submit | Kim → Tân/Hào | source, payload, case_id?, expected_revision?, sms_meta?. Không có case_id thì tạo mới. |
| analyze | Hưng → Kim | evidence_id, canonical_text, source → risk, summary, signals, verification_steps, engine_version, score?. |
| Kết quả/lỗi | Kim → Hào | case_id và revision cho thành công. ValidationError, CaseNotFound, AnalysisError, StorageError dùng trạng thái xử lý riêng. |
| Inbox/hồ sơ/Job | Kim → Hào | Quan sát thay đổi dữ liệu để app đang mở và lần mở sau đều hiện cảnh báo. |
| Thông báo | Kim → Tân | Sau commit, gửi case_id. Tân đọc lại chế độ/quyền/kênh; mở đúng hồ sơ khi chạm. |
| Xóa | Hào → Kim → Tân | Xóa trong kho, ngăn worker ghi lại và hủy thông báo tương ứng. |

Bốn giá trị risk dùng đúng chuỗi high, caution, no_signal, insufficient. P0 không yêu cầu API máy chủ để phân tích. Ghi phiên bản model/quy tắc thật sự được chạy.

## 7. Mốc bàn giao trong 22 giờ

| Mốc | Tân | Hưng | Hào | Kim | Điều kiện tích hợp |
|---|---|---|---|---|---|
| 0–2h | Khung app, máy thử, quyền | Kết quả mẫu, preprocessing, rules cơ bản | Khung màn hình với dữ liệu mẫu | Contract, database, submit mẫu | Cả nhóm thống nhất build và kiểu dữ liệu |
| 2–6h | Nhận/ghép SMS thật, thông báo | Analyzer cục bộ bản đầu; chuẩn bị dữ liệu train | Nhập tay, kết quả, trạng thái quyền | Job → Worker → analyzer → hồ sơ | Một SMS và một nội dung dán đi trọn luồng |
| 6–12h | Ca quyền, SMS trùng/nhiều mảnh | Train model, xuất bundle, đối chiếu Kotlin | Inbox, lịch sử, bổ sung và chia sẻ | Retry, claim, transaction, revision | High hiện trong app dù tắt thông báo |
| 12–16h | Hỗ trợ crash/notify/xóa | Đo model và sửa lỗi preprocessing | Xóa, lỗi/thử lại, kiểm tra dễ dùng | Tích hợp model, xóa và hết hạn; P1 nếu kịp | Chạy các ca P0 của PDF |
| 16–20h | Kiểm tra trên máy demo | Hoàn tất bảng số đo | Hoàn thiện màn hình, minh chứng | Cài bản release, đo và tổng hợp lỗi | Chỉ sửa lỗi ảnh hưởng demo |
| 20–22h | Giữ thiết bị và SMS thử | Giải thích AI, nêu số thực | Chuẩn bị thao tác trình diễn | Chốt APK, demo dự phòng | Demo đã tập trọn luồng và có APK lưu sẵn |

Đây là mốc phối hợp đề xuất. Nếu chậm, dồn người xử lý điểm nghẽn của luồng lõi trước P1.

## 8. Quy ước Git và Codex

- Tân tạo khung dự án rồi đưa lên main để cả nhóm lấy cùng nền tảng. Mỗi người tạo nhánh như đã nêu.
- Kim sở hữu shared contract; mọi thay đổi tên trường/chữ ký hàm cần báo nhóm và cập nhật bên gọi trong cùng lần tích hợp.
- Mỗi người giao Codex phạm vi module mình sở hữu, kèm PDF v3 và file phân công này. Sau mỗi phần, yêu cầu liệt kê file đổi và cách chạy kiểm tra.
- Khi chưa có module thật, dùng mẫu theo đúng contract. Thay mẫu bằng module thật trước khi báo hoàn thành.
- Pull Request nhỏ, ghi cách kiểm tra và phần phụ thuộc. Kim tích hợp từ giờ 2–6, giữ main chạy được.
- Tân giữ AndroidManifest/build; người cần đổi báo Tân tích hợp. Kim giữ schema và migration. Hào giữ navigation giao diện. Tránh sửa trùng các file này.
- Trước commit, xem danh sách file. Không đưa nguyên SMS thật, khóa bí mật hoặc dữ liệu cá nhân vào repo.

## 9. Checklist hoàn thành chung

| Kiểm tra | Chủ trì | Bằng chứng cần ghi |
|---|---|---|
| Cài mới, bật/tắt, từ chối/thu hồi quyền | Tân + Hào | Máy/Android/quyền và kết quả màn hình |
| SMS high khi app mở/đóng, quyền notify bật/tắt | Tân + Hào + Kim | Cả bốn tổ hợp có Inbox đúng, notify đúng điều kiện |
| Callback trùng, claim đồng thời, ghép mảnh, hai OTP khác nhau | Tân + Kim | Counter analyze, số Job/hồ sơ/Inbox |
| Crash/retry/failed và lỗi SQLite | Kim | Trạng thái trước/sau, kết quả phục hồi; nhận diện cửa sổ có thể suy luận lại |
| 12 mẫu trang 15 và ca caution | Hưng + Kim | Nhãn kỳ vọng/thực tế và ca sai |
| Train/test độc lập, model vs rules | Hưng + Kim | Số mẫu thật/mô phỏng, nguồn, bảng đo thực |
| Bổ sung dữ kiện, revision, nhập lại, xóa/cascade | Hào + Kim | Giữ mã hồ sơ và bằng chứng cũ, worker không tái tạo sau xóa |
| Ngoại tuyến, riêng tư và tốc độ | Cả nhóm | Log sạch, bản chia sẻ sạch, mục tiêu ≥9/10 mẫu suy luận cục bộ dưới 2 giây; đo riêng độ trễ SMS đến cảnh báo |
| Một người ngoài nhóm thử app | Hào | Người thử hiểu được bước xác minh sau đọc kết quả |
| QR/bản tin nếu có P1 | Kim + Hào | Xác nhận dữ kiện, không tự mở link, nguồn/ngày/nhãn và trạng thái tin cũ |

Kết quả model và Android trong file này là đầu việc phải thực hiện, chưa phải kết quả đã đo. Mỗi người báo hoàn thành bằng commit, cách chạy và kết quả kiểm tra, cùng lỗi còn tồn tại.
