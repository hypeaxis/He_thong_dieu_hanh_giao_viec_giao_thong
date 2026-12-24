# Changelog · WO Backend API Contract

## [1.1.1] - Sửa server ngày 24/12/2026 (vòng F03, BE-002, BE-020, BE-021, BE-022, chưa có xác nhận từ Ning)

`openapi.yaml` không đổi. Chỉ mã lỗi của dữ liệu sai thay đổi, client gửi đúng hợp đồng không phải đổi.

- **T04–T11, L03**, ID trên đường dẫn bằng 0, âm hoặc quá 15 chữ số: luôn trả `400 BAD_REQUEST`. Trước đây trả `422` nếu body cũng sai, ví dụ thiếu `expectedVersion`.
- **T01 (`POST /tickets`)**, `Idempotency-Key` thiếu hoặc sai dạng: luôn trả `400`. Trước đây khóa sai dạng trả `422` nếu body cũng sai.
- **A09 (`GET /users/{id}/history`)**, `from` và `to`: chỉ nhận đúng dạng `YYYY-MM-DD`, năm 4 chữ số, không có dấu hay khoảng trắng. Giá trị khác trả `400`. Trước đây `+10000-01-01` hoặc ngày có khoảng trắng thừa được nhận, còn `+999999999-12-31` trả `500`.
- **N01 (`POST /alarms`)**, `sourceSystem`: giới hạn 40 ký tự tính cả sau khi viết hoa (`ß` thành `SS`), quá thì trả `422`. Trước đây trả `500`.
- **A05 (`POST /devices`)**, `registrationSeq` là số nguyên lớn hơn int64: trả `422` như mọi giá trị ngoài khoảng. Trước đây trả `400`.

## [1.1.1] - Sửa server ngày 23/12/2026 (vòng F02, BE-010, chưa có xác nhận từ Ning)

`openapi.yaml` không đổi: `dueAt` vẫn là chuỗi `date-time`. Server nay kiểm đúng điều đó.

- **T01 (`POST /tickets`), T04 (`POST /tickets/{id}/assign`)**, `dueAt`: chỉ nhận chuỗi ISO 8601 có offset, ví dụ `"2027-01-01T10:00:00+07:00"` hoặc `"2027-01-01T03:00:00Z"`. Giá trị khác trả `400 BAD_REQUEST`. Trước đây số và chuỗi toàn chữ số (`1798700000`, `"1798700000"`) được nhận và hiểu là số giây từ 1970.
- Offset phải có dấu hai chấm (`+07:00`, không phải `+0700`), không có khoảng trắng ở đầu hoặc cuối, và thời điểm sau khi đổi sang UTC không quá năm 9999.
- Client gửi đúng hợp đồng không phải đổi. Response vẫn là UTC có hậu tố `Z`.

## [1.1.1] - Sửa bản dự thảo ngày 22/12/2026 (lô F1 và F3, chưa có xác nhận từ Ning)

Số bản giữ nguyên 1.1.1. Không thêm API, không đổi tên trường, không đổi quyền. Ba mục T02, T03, A02 chỉ sửa chỗ tài liệu ghi sai, hành vi HTTP không đổi. Mục D01 và L03 đi kèm thay đổi hành vi.

- **T02 (`GET /tickets`)**, tham số `sort`: danh sách giá trị là `priority,asc` và `createdAt,desc`. Bản trước thiếu dấu nháy nên bị đọc thành bốn giá trị `priority`, `asc`, `createdAt`, `desc`.
- **T03 (`GET /tickets/{id}`)**, `events[].fromStatus`: cho phép `null` (sự kiện `CREATED` không có trạng thái trước). Bản trước ghi `nullable` cạnh `$ref`, OpenAPI 3.0 bỏ qua nên thành không được null.
- **A02 (`POST /auth/logout`)**: thêm mã `503` (`WRITE_BUSY`), vì lệnh này khóa dòng thiết bị như các lệnh ghi khác (`docs/wo-be/07-TRANSACTIONS.md`, mục Khóa lâu).
- **L03 (`PATCH /schedules/{id}`)**: `nextRunAt` chỉ được tính lại khi `cronExpr` thực sự đổi hoặc lịch được bật lại. Trước đây mọi lần sửa đều tính lại, nên sửa tiêu đề đúng lúc lịch vừa đến hạn làm mất lần chạy đó.
- **D01 (`GET /dashboard/summary`)**: thêm mã `400` (`BAD_REQUEST`). API này không nhận query nào; trước đây query lạ bị bỏ qua, nay bị từ chối như mọi API khác (`docs/wo-be/04-API-CONTRACT.md`, mục 8, quy tắc 5).

## [1.1.1] - 2026-12-18 (DỰ THẢO — CHƯA CÓ XÁC NHẬN C01–C09 TỪ NING)

> **Trạng thái hợp đồng:** Bản dự thảo triển khai cục bộ theo `docs/wo-be/04-API-CONTRACT.md` (BE v1.1.1 / WO Demo v3.1.1). Chưa nhận được phản hồi xác nhận chính thức từ Ning cho các mục **C01–C09**; không ghi nhận là đã duyệt.

### Ánh xạ thư mục repo (B01.1)

| Đường dẫn trong tài liệu | Đường dẫn thực tế trong repo | Ghi chú |
|---|---|---|
| `backend/` | `D:\EPASS\work-order-backend\` (gốc repo) | Giữ nguyên project Initializr (`pom.xml`, `mvnw`, `mvnw.cmd`) — Spring Boot 4.2.1, Java 25, Jar, Properties |
| `backend/src/main/java/vn/demo/wo/` | `src/main/java/com/paul/work_order_backend/` | Giữ package gốc do Initializr tạo (`com.paul:work-order-backend`), chia package theo lớp như file 02 |
| `backend/src/main/resources/db/migration/` | `src/main/resources/db/migration/` | Flyway V1–V3 cho Oracle |
| `backend/docs/PROGRESS.md` | `docs/PROGRESS.md` | Giữ nguyên thư mục tham chiếu `docs/wo-be/` |
| `contracts/` | `contracts/` | `openapi.yaml`, `CHANGELOG.md`, `fixtures/`, `postman/` |
| `infra/` | `infra/` | Hợp nhất từ `compose.yaml` gốc vào `infra/compose.yaml`, thêm `.env.example` và `README.md` |

### Các điểm thay đổi trọng tâm bản 1.1.1

- **A05 (`POST /devices`)**: Bắt buộc `registrationSeq` (1–999999999999999); lỗi `409 STALE_DEVICE_REGISTRATION` khi số gửi lên `<=` mốc lưu. Bảng `USER_DEVICES` có cột `registration_seq`.
- **A02 (`POST /auth/logout`)**: Thu hồi liên kết máy theo cặp `(deviceId, bindingId)` hoặc `{}` khi chỉ kết thúc phiên.
- **T10 (`POST /tickets/{id}/complete`)**: Giới hạn mỗi ảnh tối đa 5.242.880 byte và **20.000.000 pixel** (`width * height`, kiểm tra từ header định dạng ảnh); vượt giới hạn trả `422 INVALID_IMAGE` tại `imageKeys`.
- **T02 / T03**: Chỉ `T02` (`GET /tickets`) phân trang; `T03` (`GET /tickets/{id}`) trả một `WoDetailDto` (không bọc `Page`), trả đủ 3 mảng `alarms`, `evidences`, `events` theo quyền; truyền `page`, `size`, `sort` vào T03 trả `400 BAD_REQUEST`.
- **Kiểu định danh**: ID nội bộ là số nguyên dương (`int64`, tối đa 15 chữ số); `externalTicketId`, `externalAlarmId`, `sourceSystem`, `woCode` là chuỗi giữ số 0 đầu (ví dụ `"00042"`).
- **Cấu hình JWT**: Sử dụng `JWT_SECRET_BASE64` (>= 32 byte sau giải mã Base64).

### Trạng thái các điểm cần thống nhất với Ning (C01–C09)

| Mã | Nội dung đề xuất chuẩn demo | Trạng thái |
|---|---|---|
| C01 | Một cặp `(sourceSystem, externalTicketId)` chỉ có một WO suốt vòng đời | Chờ xác nhận từ Ning |
| C02 | CD duyệt mọi WO; hoãn tự duyệt, báo hết alarm và đồng bộ ngược | Chờ xác nhận từ Ning |
| C03 | Tạo tay có hạn; giao alarm lần đầu phải thêm hạn; lịch lấy giờ sinh thực tế + `durationMinutes` | Chờ xác nhận từ Ning |
| C04 | Lịch và Chạy ngay giao thẳng FT cấu hình; FT bị khóa chuyển `WAITING_CD` | Chờ xác nhận từ Ning |
| C05 | A09 nhóm 1 dòng/WO theo ngày giao, cộng thời gian từng lượt đã nộp (gồm pause), quy lần trả cho người nộp | Chờ xác nhận từ Ning |
| C06 | CD/ADMIN xem mọi lượt; FT chỉ xem bằng chứng do chính mình nộp | Chờ xác nhận từ Ning |
| C07 | `expectedVersion` cho WO/lịch, `Idempotency-Key` cho T01/L04, A05 `registrationSeq`, A02 `bindingId` | Chờ xác nhận từ Ning |
| C08 | URL PUT/GET tối đa 600s; ảnh tối đa 5 MiB và 20.000.000 pixel | Chờ xác nhận từ Ning |
| C09 | Gửi FCM theo token native; nhật ký có cấu trúc, hoãn bảng lưu push riêng | Chờ xác nhận từ Ning |
