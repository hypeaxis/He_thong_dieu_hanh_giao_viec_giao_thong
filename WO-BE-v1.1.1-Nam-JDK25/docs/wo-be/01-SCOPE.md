# 01 · Biên phạm vi và quy tắc nghiệp vụ phía server

**Chủ trì** — Nguyễn Xuân Nam. Kết quả cần bàn giao là một dịch vụ Java chạy độc lập, hợp đồng REST, hạ tầng thử, kiểm thử và bằng chứng chạy lại. Người thực hiện có thể dùng các phiên HTTP độc lập để mô phỏng mọi tác nhân.

## 1. Thứ tự ưu tiên

- **Đã chốt** — Các quyết định trong bảng dưới có ưu tiên cao nhất. Giữ Spring Boot 4.2.1, Oracle, Redis, MinIO, Firebase Admin SDK, Flyway và mô hình 7 bảng nghiệp vụ của v3.
- **Mặc định đề xuất** — Các tên lớp, phiên bản thư viện, ngưỡng, cổng, thuật toán và định dạng chưa được chốt riêng dùng mặc định trong bộ BE này khi giao triển khai. Nếu repo đã có cách tương đương, ghi ánh xạ và giữ tương thích giao tiếp.
- **Chưa xác minh** — Chưa chạy phần mềm. Firebase chưa sẵn sàng. Không dùng kết quả giả lập để tuyên bố nhà cung cấp đã nhận thông báo.

| Quyết định | Điều kiện cần chứng minh |
|---|---|
| FT nộp mô tả hoặc ít nhất một ảnh | Chỉ chữ, chỉ ảnh, cả hai đều được. Không có cả hai trả 422. Mỗi lần nộp lại phải dùng bằng chứng mới. |
| Một WO cho một cặp nguồn và ID ticket | GNOC/T1, GNOC/T2, NOCPRO/T1 là ba WO dù sự cố cùng trạm, cùng mã. |
| Không tạo lại khi đã kết thúc | Gửi lại sau CLOSED hoặc REJECTED_BY_CD trả đúng ID và trạng thái cũ, không thay đổi dữ liệu hoặc phát lại push. |
| Máy cá nhân chạy Docker | Oracle, Redis và MinIO ở Compose. Spring Boot chạy trên host theo mặc định. Kịch bản thử API có thể chạy hoàn toàn trên máy. |
| Chỉ phụ trách Backend | Mọi kiểm tra dừng ở hợp đồng HTTP, dữ liệu, tác vụ nền và kết quả gửi của server. Không phụ thuộc dự án khác. |

## 2. Danh tính và quyền

**WO** là Work Order hay phiếu công việc. `ticketId` là khóa nội bộ. `woCode` là mã dễ đọc. `externalTicketId` thuộc hệ thống nguồn. `externalAlarmId` phân biệt các cảnh báo trong cùng một ticket. Không dùng một trường thay cho trường khác.

| Tác nhân | Làm được gì | Không được phép |
|---|---|---|
| ADMIN | Xem mọi WO, lịch sử FT, thống kê, quản lý CD/FT, thiết bị, lịch và mô phỏng nguồn | Tự thay CD duyệt hoặc thay FT nộp |
| CD | Tạo tay, giao, từ chối, duyệt, yêu cầu làm lại, xem FT hoạt động, lịch sử FT, thống kê và mô phỏng | Sửa lịch, quản trị tài khoản, hành động thay FT |
| FT | Đăng ký máy, đọc WO được giao, nhận, từ chối, tạm dừng, tiếp tục, nộp | Xem WO đã chuyển người, tự đóng hoặc chọn người duyệt |
| SOURCE | Tác nhân của CREATED khi N01 sinh WO, do ADMIN hoặc CD mô phỏng | Đăng nhập hoặc tự gọi lệnh xét duyệt |
| SYSTEM | Sinh WO theo lịch, giao lần đầu theo cấu hình, gửi sau commit | Duyệt, nhận lệnh giao tùy ý từ client |

### Ba loại việc

1. **MANUAL** — CD phải nhập dueAt trong tương lai. Có FT hoạt động thì S01 và S02 trong một giao dịch, còn lại chờ CD.
2. **SCHEDULED** — Lịch và Chạy ngay lấy hạn từ lúc tạo thực tế cộng durationMinutes. Giao ngay FT của lịch. Nếu FT đã bị khóa thì chờ CD và giữ hạn.
3. **ALARM** — Ticket mới chờ CD, chưa có hạn. Lần giao đầu phải nhập hạn trong tương lai. N01 chỉ mở ở profile demo/it.

| Hành động | Kết quả | Hạn |
|---|---|---|
| CD từ chối tiếp nhận | REJECTED_BY_CD | Giữ nguyên, có thể chưa có hạn |
| FT từ chối nhận việc | WAITING_CD, bỏ FT hiện tại, lưu lý do | Không đổi |
| CD không duyệt bằng chứng | WAITING_FT, tăng lượt, phải nhận lại | Không đổi |
| CD duyệt | CLOSED | Không đổi |

A09 cho ADMIN và CD tra lịch sử cả FT ngừng hoạt động nếu biết ID. Truy vấn theo **ngày giao**. Ghi nhận đã bị trả cho FT đã nộp lượt trước, không cộng cho người mới. Xem ví dụ tại [09](./09-ALARMS-SCHEDULES.md).

## 3. Mặc định dùng xuyên suốt

- CRITICAL → P1, MAJOR → P2, MINOR → P3, WARNING → P4. Chỉ nâng ưu tiên khi một alarm mới nặng hơn thuộc cùng ticket chưa kết thúc. Giữ metadata ban đầu còn lại.
- Thứ tự mặc định P1 đến P4, hạn tăng, NULL cuối, ID tăng. Lưu giờ UTC, cron theo Asia/Ho_Chi_Minh. Quá hạn nếu dueAt trước thời điểm chốt và chưa kết thúc. Không tính lại hạn khi pause.
- T10 hợp lệ luôn vào PENDING_APPROVAL. Chỉ CD được duyệt, không phụ thuộc cảnh báo còn hay hết. Mỗi lượt nộp giữ riêng bằng chứng và lý do bị trả.
- Tối đa 5 ảnh JPEG/PNG. Mỗi ảnh từ 1 tới 5.242.880 byte và tối đa 20.000.000 pixel. Một ảnh sai khiến cả lệnh có ảnh bị từ chối. Nộp lại chỉ chữ là một yêu cầu hợp lệ khác.
- Gửi ASSIGNED, REASSIGNED và CLOSED cho mọi thiết bị hoạt động có token của FT đích. Chỉ A08 nhắm một máy cụ thể. Không dùng FCM khi chưa có cấu hình.
- A05 chỉ nhận registrationSeq lớn hơn mốc lưu của cùng bản cài, kể cả khi máy đã đổi FT. A02 thu hồi theo bindingId. Hai cơ chế xử lý hai trường hợp khác nhau theo [file 06](./06-AUTH-DEVICES-PUSH.md).
- Để sau demo phần tự duyệt, nhận sự kiện hết cảnh báo, đồng bộ ngược, kết nối nguồn thật và bảng lưu push. Demo dùng log có cấu trúc. Không thêm route dự phòng.

## 4. Định nghĩa hoàn tất

Backend có thể bàn giao độc lập ở chế độ MOCK khi [B01–B08](./11-IMPLEMENTATION.md) có bằng chứng phần bắt buộc, 26 API khớp hợp đồng, 7 bảng hoạt động trên Oracle và [các ca bắt buộc](./12-TEST-PLAN.md) đều qua. Báo trạng thái FCM thật riêng. Nếu chỉ thử bằng mock repository, chưa được ghi đạt Oracle hoặc MinIO.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
