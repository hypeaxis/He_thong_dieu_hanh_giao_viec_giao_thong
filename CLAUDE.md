For unfamiliar or complex features, research existing open-source projects on GitHub before implementing. Compare their approaches, architecture, licenses, and trade-offs. Choose the most suitable solution for the current project instead of reinventing the wheel


## Dự án: Hệ thống giao việc và xử lý cảnh báo (WO)

Demo một WO (Work Order, phiếu công việc; ticket và WO là một) đi trọn vòng đời: sinh từ 3 nguồn (cảnh báo, định kỳ, CD tạo tay) → đẩy thông báo xuống điện thoại đúng FT → FT đóng việc kèm mô tả hoặc ảnh → CD phê duyệt đóng. Web quản trị cho CD và quản trị viên, app mobile cho FT.

### Tài liệu (đọc trước khi code)

- [docs/dac-ta-demo.md](docs/dac-ta-demo.md): đặc tả demo (luồng, trạng thái, dữ liệu, màn hình, API, kế hoạch 5 ngày).
- [docs/cac-diem-can-lam-ro.md](docs/cac-diem-can-lam-ro.md): câu hỏi mở và giả định đang dùng, đánh số `#N`.
- `docs/images/`: sơ đồ luồng WO và vòng đời 7 trạng thái.
- [API Contract v1.1.1](docs/WO-Demo-v3.1.1-Nam-Ning/WO-Demo-v3.1.1/04-API-CONTRACT.md) của Nam: tên trường, mẫu JSON, mã lỗi của 26 thao tác. Tên trường và mã lỗi theo hợp đồng, không tự đặt. Còn là dự thảo tới khi chốt C01–C09.
- Nguồn gốc là bản Claude Docs; file markdown trong `docs/` là bản xuất. Spec đổi thì xuất lại, không sửa tay lệch khỏi bản gốc.
- Ghi chú họp, sơ đồ luồng WO và stack là đã chốt. Mọi thứ khác là giả định: trước khi đổi hành vi, tra câu tương ứng trong file câu hỏi; trong code, comment giả định kèm số câu (ví dụ `// giả định câu #29`).

### Vai trò

`ADMIN` (web), `CD` điều phối (web), `FT` nhân viên hiện trường (app). Hai bên tự động: hệ thống nguồn (GNOC, NOCPRO, QLCTKT… demo dùng màn hình mô phỏng gọi `POST /alarms`) và bộ lập lịch. Vai trò "cấp trên" cài hạn xử lý chưa có trong demo, CD cài thay (câu #28).

### Stack và phân công

| Thành phần | Công nghệ | Phụ trách |
| --- | --- | --- |
| Backend | Java Spring Boot, JWT không lưu phiên | Nguyễn Xuân Nam |
| DB | Oracle, 7 bảng; bool dùng `NUMBER(1)`; tên bảng tránh từ khóa (`APP_USERS`, `WORK_ORDERS`) | Nguyễn Xuân Nam |
| Redis | Chỉ chống tạo trùng WO (`SETNX` + TTL); không lưu phiên, không làm hàng đợi | Nguyễn Xuân Nam |
| Ảnh | MinIO, presigned URL; ký bằng `MINIO_PUBLIC_ENDPOINT` (IP LAN/domain), không ký `localhost`; không mở public bucket | Backend |
| Push | FCM qua Firebase Admin SDK, `@Async`, ghi kết quả gửi vào log có cấu trúc, không lưu DB (C09) | Backend |
| Web | React / Next.js | ning |
| App | React Native, Expo development build (không dùng Expo Go), TypeScript, `@react-native-firebase/messaging`; chỉ Android, iOS để sau | ning |

Hạ tầng demo: một máy chủ chạy backend, Oracle, Redis, MinIO bằng Docker Compose.

### Bất biến nghiệp vụ (code phải giữ)

- 7 mã trạng thái dùng chung backend/web/app: `WAITING_CD`, `WAITING_FT`, `IN_PROGRESS`, `PAUSED`, `PENDING_APPROVAL`, `CLOSED`, `REJECTED_BY_CD`. Bảng chuyển hợp lệ ở mục "Vòng đời ticket" của đặc tả; chuyển khác trả 409.
- Mọi thay đổi trạng thái đi qua **một hàm duy nhất** ở backend: kiểm tra chuyển hợp lệ, ghi `TicketEvent`, gửi thông báo nếu cần. Không cập nhật cột trạng thái ở chỗ khác.
- Bắt buộc lý do khi: từ chối (CD và FT), tạm dừng, không duyệt. `not_ok` bắt buộc chọn FT (mặc định FT cũ, câu #7). Hoàn thành phải có mô tả hoặc ít nhất 1 ảnh.
- Chỉ CD đóng WO (`approver_type` luôn `CD` trong demo). FT từ chối → `WAITING_CD`; CD không duyệt → `WAITING_FT`.
- WO định kỳ vào thẳng `WAITING_FT` của FT cài trong lịch, không qua CD (câu #9).
- CD tạo WO tay có chọn FT: tạo ở `WAITING_CD` rồi chuyển ngay `WAITING_FT` trong cùng thao tác, ghi 2 event.
- Cảnh báo trùng xét theo hệ thống nguồn + mã ticket bên nguồn (C01, câu #29): WO chưa kết thúc → gắn cảnh báo vào WO đó, nâng ưu tiên nếu nặng hơn, không ghi event đổi trạng thái; WO đã kết thúc → trả WO cũ, không tạo mới.
- Ưu tiên P1–P4; cảnh báo quy đổi: nghiêm trọng P1, cao P2, trung bình P3, thấp P4 (câu #13).
- Hạn xử lý: CD nhập khi tạo tay hoặc khi giao WO từ cảnh báo (phải sau giờ hiện tại); WO định kỳ = giờ chạy + `durationMinutes` của lịch. Lịch có FT không hoạt động → WO vào `WAITING_CD` (SCHEDULE_FT_INACTIVE). WO chưa có hạn hiện "Chưa có hạn", xếp cuối, không tính quá hạn. Thời gian tạm dừng không trừ khỏi hạn (câu #25).
- Không nhắc lại/chuyển cấp khi chậm phản hồi (câu #5); không báo trạng thái ngược về hệ thống nguồn, chỉ lưu mã WO bên nguồn (câu #11).
- Thông báo đẩy chỉ tới thiết bị `is_active = 1` của FT được giao; payload `data` toàn chuỗi: `type` (ASSIGNED/REASSIGNED/CLOSED/TEST), `ticketId`, `eventId`, `woCode`, `priority`; app tự gọi API lấy chi tiết. Đăng ký thiết bị kèm `registrationSeq` tăng dần (cũ hơn → 409); đăng xuất gỡ đúng `bindingId`. Đăng nhập trên máy đang gắn user khác thì chuyển thiết bị sang user mới; đăng xuất hoặc FCM báo token hỏng → `is_active = 0`.
- API: FT chỉ thấy/thao tác WO của mình (WO người khác trả 404). Lỗi luôn dạng `{ code, message, fieldErrors[], currentVersion, traceId }`; 400 sai cú pháp, 401 chưa đăng nhập, 403 sai vai trò, 404 ngoài phạm vi, 409 sai phiên bản (`expectedVersion`)/sai trạng thái, 422 thiếu dữ liệu nghiệp vụ (lý do, hạn, mô tả/ảnh).
- Web tự làm mới mỗi 5 giây nhưng không đóng hộp thoại hay xóa nội dung đang nhập.
- Chừa sẵn, để trống trong demo: `approver_type`, `ai_confidence`, `ai_note` (AI ViettelAI, câu #22).

### Đề xuất không áp dụng

Hai đề xuất của team kỹ thuật bị loại vì trái ghi chú họp: tự phê duyệt khi hệ thống nguồn báo hết cảnh báo (câu #3) và đóng ngược ticket ID về hệ thống nguồn (câu #11). Đừng đưa lại trừ khi được chốt.
