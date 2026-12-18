# Ning · Những thay đổi cần áp dụng cho React web và Android

**Nam gửi Ning · 18/12/2026 · WO Demo v3.1.1 · API Contract v1.1.1**

Thay bản kế hoạch v3.1 và API v1.1 bằng hai file cùng gói. **A05 có thêm một trường bắt buộc**. Cập nhật app, kiểu TypeScript, mock và BE cùng đợt. Không đổi đường dẫn của 26 API. Vẫn có 9 màn web, 5 phần Android và 7 trạng thái WO.

## 1. Mobile cần sửa trước

**Đăng ký máy** — Gửi `POST /devices` như mẫu sau. Số 12 chỉ minh họa cho một bản cài đã đăng ký nhiều lần.

```json
{
  "deviceId": "install-a",
  "deviceName": "Máy A",
  "platform": "ANDROID",
  "pushToken": "mock-a",
  "registrationSeq": 12
}
```

- Cấp `registrationSeq` theo bản cài, dùng chung cho mọi FT trên máy. Bắt đầu từ 1. Tăng và lưu bền vững cùng deviceId **trước khi gửi** mỗi lần đăng ký, đổi tài khoản, đổi token hoặc đổi quyền. Không đặt lại khi logout hay restart. Chỉ một nơi cấp số. Khi thiếu quyền gửi pushToken null.
- Nếu A gửi số 11 chậm, B đã đăng ký số 12 trên cùng máy, A tới sau sẽ nhận `409 STALE_DEVICE_REGISTRATION`. Số 12 gửi lặp cũng bị chặn. Bỏ phản hồi cũ, không tự chạy lại lệnh của A bằng số mới. Nếu mất phản hồi, chỉ phiên hiện tại được chủ động đăng ký lại với trạng thái mới nhất. Thiếu số trả 422, chuỗi số trả 400.
- Lưu bindingId từ A05 thành công của phiên hiện tại. **A02 vẫn gửi deviceId và bindingId**, không gửi registrationSeq. Logout cũ không gỡ B. Khi mất mạng chưa xác minh được thì không báo đã gỡ thành công.
- **Ảnh** — Tối đa 5 JPEG/PNG. Mỗi ảnh tối đa 5.242.880 byte và 20.000.000 pixel. Ảnh 6000 × 4000 cần thu nhỏ dù dưới 5 MiB. Đo lại sau xử lý. Mỗi file của T09 chỉ có contentType và sizeBytes. PUT nhị phân không JWT. T10 trả 422 INVALID_IMAGE nếu vượt giới hạn.
- **409 sau PUT** — Đọc lại T03. Nếu còn quyền, cùng lượt, IN_PROGRESS thì giữ nháp, giải thích thay đổi, để FT xác nhận lại rồi xin T09 mới, PUT lại và nộp lại. Nếu đổi lượt hoặc mất quyền thì bỏ nháp. Nếu mất phản hồi T10, kiểm tra kết quả trước để không nộp hai lần.

## 2. Web và gói TypeScript dùng chung

| Việc | Kỳ vọng |
|---|---|
| Kiểu dữ liệu | ID nội bộ là số. ID nguồn như `"00042"`, deviceId, bindingId và traceId là chuỗi. data của FCM dùng chuỗi |
| DTO và lỗi | Bổ sung registrationSeq kiểu number nguyên dương vào RegisterDeviceRequest và lỗi 409 mới. Không đòi trường này trong response. Web quản trị không gọi A05 |
| Danh sách và chi tiết | T02 trả Page. T03 trả trực tiếp WoDetailDto có ba mảng alarms, evidences, events theo quyền. Không thêm page, size hoặc sort vào T03 |
| Đúng ID thiết bị | User 31 và Device 51 thì A06 và A09 dùng 31. A07 và A08 dùng 51. Tạo FT chưa tạo máy, phải đăng nhập A01 rồi A05 trước khi thử gửi |
| Cấu hình ghép | Gửi Nam Origin web thực tế gồm giao thức và cổng, xác minh API và URL ảnh trên cùng Wi-Fi. Biến JWT và khóa Firebase Admin do Nam giữ, không đưa vào React |

## 3. Ca cần chạy lại khi ghép

- [ ] E01 và E03 kiểm kiểu ID, yêu cầu đăng ký tới sai thứ tự và logout cũ.
- [ ] E04 tạo FT C, C đăng nhập và đăng ký máy riêng, ADMIN tra máy, gửi thử, gỡ, gửi lại.
- [ ] E10 giao lại thì FT phải Tiếp nhận T06 trước khi Tạm dừng T07.
- [ ] E12 so ảnh 20 và 24 triệu pixel. E25 thêm alarm sau PUT, chỉ có một lần nộp thành công.
- [ ] E26 kiểm tra restart, đổi người và refresh token. E27–E32 cần Android thật và FCM. MOCK hoặc 202 chưa chứng minh máy đã nhận.

**Lịch ghép dự kiến** — Ngày 1 dữ liệu mẫu. Ngày 2 đăng nhập và WO tay nộp chữ. Ngày 3 ảnh, cảnh báo và lịch sử FT. Ngày 4 lịch tự chạy, dashboard và ghép máy. Ngày 5 tổng duyệt hai lượt. Nam sẽ báo API nào đã sẵn sàng theo từng mốc.

**Phản hồi giúp Nam trước khi chốt** — Ưu tiên C07 về bộ đếm đăng ký máy, C08 về giới hạn ảnh và C09 về khả năng thử FCM trên hai máy. Ghi mã mục cần sửa, ví dụ đầu vào và kết quả mong muốn. Nếu chưa có Firebase hoặc máy, ghi rõ để hai bên tiếp tục thử bằng MOCK.

Bản đầy đủ nằm trong `WO-Demo-v3.1.1-Ning-React.md`. Chương 12 có prompt giao việc, chương 07 và 08 hướng dẫn từng màn, chương 09 có các ca E, phụ lục 04 là hợp đồng mới.
