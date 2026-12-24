# WO Backend (BE v1.1.1 · API Contract v1.1.1)

Dịch vụ Backend cho hệ thống giao việc và cảnh báo (Work Order).

- **Stack**: Java 25, Spring Boot 4.2.1, Maven Wrapper 3.10.2, Oracle Free 23, Flyway 12 (`V1`–`V3`, 7 bảng nghiệp vụ), Redis 7.4, MinIO, Spring Security + JWT HS256 (Nimbus), Springdoc OpenAPI 3.0.3, Firebase Admin SDK (`PUSH_PROVIDER=MOCK` mặc định).
- **Hợp đồng & Postman**:
  - [contracts/openapi.yaml](contracts/openapi.yaml) — OpenAPI 3.0.3 (`info.version: 1.1.1`, đủ 26 `operationId`)
  - [contracts/CHANGELOG.md](contracts/CHANGELOG.md) — Ánh xạ thư mục và trạng thái C01–C09
  - [contracts/fixtures/](contracts/fixtures/) — JSON mẫu hợp lệ, không hợp lệ và lỗi
  - [contracts/postman/WO-Backend.postman_collection.json](contracts/postman/WO-Backend.postman_collection.json) & [WO-Local.postman_environment.json](contracts/postman/WO-Local.postman_environment.json)

## 1. Khởi chạy từ checkout sạch (Windows PowerShell)

### Bước 1: Kiểm tra JDK 25 và Docker
```powershell
java -version
.\mvnw.cmd -version
docker compose version
```

### Bước 2: Khởi động Oracle, Redis, MinIO

> **Chỉ dùng `infra/compose.yaml`.** Đừng chạy `docker compose up` mà thiếu `-f infra/compose.yaml`. Đừng dùng `down -v`, lệnh đó xóa dữ liệu.

```powershell
Copy-Item infra\.env.example infra\.env
# Điền mật khẩu và JWT_SECRET_BASE64 trong infra\.env. Cách sinh khóa JWT ghi ngay trong file
docker compose --env-file infra/.env -f infra/compose.yaml config --quiet
docker compose --env-file infra/.env -f infra/compose.yaml up -d
docker compose --env-file infra/.env -f infra/compose.yaml ps
```

### Bước 3: Chạy Unit Tests (không cần Docker)
```powershell
.\mvnw.cmd clean test
```

### Bước 4: Chạy toàn bộ Integration Tests trên schema thử riêng `WO_IT`
```powershell
.\mvnw.cmd -Pit clean verify
```

### Bước 5: Chạy Backend chế độ Demo (`WO_DEMO`, `PUSH_PROVIDER=MOCK`)
Nạp biến môi trường từ `infra/.env` vào phiên PowerShell hiện tại rồi chạy:
```powershell
Get-Content infra\.env | Where-Object { $_ -and -not $_.StartsWith('#') } | ForEach-Object {
  $k, $v = $_ -split '=', 2
  [Environment]::SetEnvironmentVariable($k.Trim(), $v.Trim(), 'Process')
}
$env:SPRING_PROFILES_ACTIVE = 'demo'
$env:SPRING_DATASOURCE_USERNAME = 'WO_DEMO'
$env:SPRING_DATASOURCE_PASSWORD = $env:WO_DEMO_DB_PASSWORD
$env:MINIO_BUCKET = 'wo-demo'
$env:MINIO_ACCESS_KEY = $env:MINIO_DEMO_ACCESS_KEY
$env:MINIO_SECRET_KEY = $env:MINIO_DEMO_SECRET_KEY
.\mvnw.cmd spring-boot:run
```
- Swagger UI: `http://127.0.0.1:8080/swagger-ui/index.html`
- OpenAPI JSON: `http://127.0.0.1:8080/v3/api-docs`
- Health: `http://127.0.0.1:8080/actuator/health`

### Cho máy khác trong mạng riêng tải ảnh

Mặc định MinIO chỉ nghe `127.0.0.1`. Khi web hoặc app chạy ở máy khác, dùng thêm `infra/compose.lan.yaml` và đặt `MINIO_PUBLIC_ENDPOINT` theo IP LAN. Các bước: [infra/README.md](infra/README.md).

### Chạy kịch bản Postman

Collection gồm folder 00 đến 09, đủ 26 API, có tải ảnh thật (`contracts/postman/sample.jpg`). Request đầu tiên tự tạo mã lượt, khóa, mã máy và ngày giờ mới, nên luôn chạy folder 00 trước.

1. Backend chạy ở `http://127.0.0.1:8080`, `PUSH_PROVIDER=MOCK`, bật lịch (`SCHEDULE_ENABLED=true`, profile `it` thì dùng `APP_SCHEDULE_ENABLED=true`). Folder 05 chờ mốc lịch 5 phút thật nên cả lượt mất tới khoảng 6 phút.
2. Chép `contracts/postman/WO-Local.postman_environment.json` ra **ngoài repo**, điền `adminPwd`, `cdPwd`, `aPwd`, `bPwd` bằng mật khẩu seed.
3. Chạy từ gốc repo, thay đường dẫn môi trường:
   ```powershell
   postman collection run contracts/postman/WO-Backend.postman_collection.json -e C:\duong-dan-ngoai-repo\wo-env.json --working-dir contracts/postman --bail --no-report-events
   ```
   `--no-report-events` là bắt buộc: mặc định CLI gửi dữ liệu lượt chạy lên Postman. Không cần đăng nhập Postman.
4. Chạy xong thì xóa file môi trường vừa chép. Màn hình CLI in cả URL ảnh có chữ ký, hãy bỏ phần sau dấu `?` trước khi lưu hoặc gửi log.

Trong ứng dụng Postman: import hai file trên, đặt Working Directory là `contracts/postman` để request PUT tìm thấy ảnh. Mỗi lượt để lại một tài khoản `pm.c.<mã lượt>`, vì hợp đồng không có API tắt tài khoản. Folder 09 gỡ máy thử và xóa token khỏi môi trường.

## 2. Danh sách 26 API thật sẵn sàng cho Web & Mobile (Ning)

- **Auth & Users**: `A01 POST /auth/login`, `A02 POST /auth/logout`, `A03 GET /users`, `A04 POST /users`, `A09 GET /users/{id}/history`
- **Devices**: `A05 POST /devices`, `A06 GET /users/{id}/devices`, `A07 DELETE /devices/{id}`, `A08 POST /devices/{id}/test-push`
- **Tickets & Evidence**: `T01 POST /tickets`, `T02 GET /tickets`, `T03 GET /tickets/{id}`, `T04 POST /tickets/{id}/assign`, `T05 POST /tickets/{id}/reject`, `T06 POST /tickets/{id}/accept`, `T07 POST /tickets/{id}/pause`, `T08 POST /tickets/{id}/resume`, `T09 POST /tickets/{id}/evidence-upload-urls`, `T10 POST /tickets/{id}/complete`, `T11 POST /tickets/{id}/approve`
- **Alarms & Dashboard**: `N01 POST /alarms` (demo/it), `D01 GET /dashboard/summary`
- **Schedules**: `L01 GET /schedules`, `L02 POST /schedules`, `L03 PATCH /schedules/{id}`, `L04 POST /schedules/{id}/run-now`

## 3. Hạn chế đã biết trong bản demo

- **JWT stateless**: `A02 POST /auth/logout` thu hồi liên kết thiết bị theo `(userId, deviceId, bindingId)` nhưng không thu hồi mọi bản sao JWT còn hạn.
- **FCM thật (Q36)**: Mặc định `PUSH_PROVIDER=MOCK` (`RecordingPushGateway`). Chưa có Firebase project/credential/token thử để chạy Q36 thật; adapter `FcmPushGateway` đã hoàn thiện và được kiểm thử bằng stub (`FcmGatewayTest`).
- **WO kẹt khi FT không phản hồi**: WO đang ở `WAITING_FT`, `IN_PROGRESS` hoặc `PAUSED` chỉ FT được giao mới xử lý tiếp được. Nếu FT không phản hồi hoặc tài khoản bị khóa, CD chưa có API để thu hồi hay giao người khác, WO đứng yên. Bản v1.1.1 giữ nguyên, không thêm API (quyết định D6).
- **Tích hợp C01–C09**: Bản dự thảo chờ xác nhận từ Ning (chi tiết tại `contracts/CHANGELOG.md`).
