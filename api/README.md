# SMS Guard API

API JSON độc lập, chạy bằng Python 3.10+ và không ảnh hưởng đến `web_python`.

## Chạy

Từ thư mục gốc dự án:

```powershell
python -m api.server
```

Mặc định API chạy trên mọi interface tại cổng `8780`. Trên iPhone, cấu hình URL API trong trình duyệt bằng:

```js
localStorage.setItem('sms-guard.api-base', 'http://IP_MAY_CHAY_API:8780/api/v1')
```

Sau đó tải lại ứng dụng. Khi API hoạt động, iPhone và Android dùng cùng model `group_cv_v1`.

Để chạy giao diện và API cùng một địa chỉ:

```powershell
python -m api.combined_server
```

Mặc định dùng cổng `8090`.

## Contract

### `GET /api/v1/health`

Trả về trạng thái dịch vụ và model đang dùng.

### `POST /api/v1/analyze`

Request:

```json
{"sender":"BANK","body":"Nội dung SMS cần kiểm tra"}
```

Response:

```json
{"data":{"sender":"BANK","riskScore":0.12,"isSpam":false,"threshold":0.5,"model":"group_cv_v1"}}
```

### `POST /api/v1/analyze/batch`

Request dùng `{ "messages": [{"sender":"...","body":"..."}] }`, tối đa 100 SMS.

Lỗi luôn có dạng `{ "error": { "code": "...", "message": "..." } }`.
