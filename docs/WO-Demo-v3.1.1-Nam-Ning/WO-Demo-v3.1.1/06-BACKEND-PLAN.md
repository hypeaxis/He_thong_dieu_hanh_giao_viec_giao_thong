# 06 · Nam phụ trách BE và bàn giao cho Ning

Nam triển khai chi tiết theo bộ **WO Backend v1.1.1** đã có. Phần này là kế hoạch chung đủ để Ning xác định khi nào thay dữ liệu mẫu bằng API thật. Dùng [04](./04-API-CONTRACT.md) cho giao tiếp, [03](./03-DATABASE.md) cho Oracle, [05](./05-STATE-MACHINE.md) cho nghiệp vụ. Các mã E là kiểm thử liên đội riêng, ngoài Q01–Q36 của BE.

## 1. Bàn giao tăng dần

| Mốc và phụ thuộc | Nam làm theo thứ tự | Ning nhận và tự kiểm tra |
|---|---|---|
| B01 · Trước khi ghép | Rà C01–C09 → OpenAPI 3.0.3 phiên bản 1.1.1 → mẫu thành công và lỗi → kiểm tra parser và đủ 26 operationId | `contracts/openapi.yaml`, `fixtures/` bên trong contracts và CHANGELOG. TS1–TS3, E01 |
| B02 · Sau B01 | Java 21 Spring Boot 3 → Oracle Redis MinIO trong Compose → Flyway và seed → CORS và cấu hình demo/it | Base URL, Origin, mã phiên bản, cách lấy tài khoản thử riêng. Preflight đúng với Authorization, Content-Type và Idempotency-Key |
| B03 · Sau B02 | A01–A08, JWT, A05 theo registrationSeq và A02 theo bindingId, MOCK → thử logout muộn và A08 | Hai phiên ADMIN/CD, hai FT, W01 M02 W06. E02–E04 |
| B04 · Sau B03 | S01–S07 → T01–T08 → danh sách và quyền → tranh chấp version | W02–W03 M02–M03. E05–E10. T03 không phân trang và có cấu trúc đầy đủ ngay cả khi các mảng rỗng |
| B05 · Sau B04 | T10 chữ → T11 → T09 và MinIO → T03 đầy đủ ảnh và lý do | W03 M04. E11–E16. Cần một lần PUT thật từ thiết bị và GET thật từ web |
| B06 · Sau B05 | N01 chỉ demo/it → chống lặp bằng Oracle → A09 đọc sự kiện → test theo lượt và ngày | W04 W07. E17–E18, E23–E24. Trả cả ví dụ B bị giao lại và B chuyển C |
| B07 · Sau B04, độc lập B06 | L01–L03 → L04 và scheduler chung hàm tạo → D01 → thử clock và 2 worker | W05 W06. E19–E22. Giao ID lịch tắt mẫu, thời điểm tự chạy và dữ liệu FT bị khóa trong test |
| B08 · Sau B05–B07 | Adapter FCM, đối chiếu OpenAPI runtime, Postman, build sạch, kiểm thử và báo cáo | Revision, mode, log đã che, traceId, E25–E32. Được chuẩn bị bộ gửi thật ngay sau B03 |

**Cách chấm theo phụ thuộc** — Đánh dấu PARTIAL cho phần chưa thể thử. Q01 và E01 so mẫu tại B01, kiểm tra preflight khi B02 có server và đối chiếu đủ OpenAPI runtime ở B08. Ở B02 chỉ kiểm phần seed và khởi động lại của Q35. B03 thử quyền và liên kết thiết bị trên các API đã có. Q05 giao WO cần B04, Q03 gọi T11 và D01 lần lượt cần B05 và B07. Ở B04 thử S01–S07. Q08 xin link và Q09 nộp lúc PAUSED cần B05. Kiểm Q31 với S08–S10 ở B05 và SYSTEM giao lịch khi có B07. Chạy E25 sau B05 và B06. B08 kiểm lại Q01–Q35 đầy đủ gồm hai đợt dữ liệu và bản export của Q35. Q36 chỉ chứng minh kết nối gửi thử, không thay E26–E32.

## 2. Ràng buộc BE dễ làm sai khi ghép

- T01 và L04 lưu khóa theo thao tác, người gọi, UUID và hash nội dung chuẩn hóa. Cùng khóa cùng payload trả 200 WO hiện tại. Khác nội dung trả 409. Lặp sau khi lịch thay đổi không sinh lại việc.
- Khóa WO trước khi đổi, kiểm tra quyền trước khi lộ version, ghi WO, evidence và event trong cùng giao dịch. Gửi sau commit. T10 phải kiểm tra lại version và lượt sau I/O ảnh. T09 cấp grant Redis theo FT, WO và lượt. Chỉ phục vụ GET cho bản final đã được BE kiểm tra và sao chép. Không ký ảnh cho FT mới nếu ảnh của người cũ.
- N01 dựa trên khóa Oracle suốt vòng đời. Redis chỉ giảm cạnh tranh. Nếu hai bản tin cùng đến, rollback lỗi unique đúng khóa rồi khóa lại WO thắng để xử lý alarm thứ hai nếu mới. Không để mất alarm khác ID.
- A09 lọc S02/S09 trong khoảng nửa mở từ đầu ngày from đến đầu ngày sau to theo Asia/Ho_Chi_Minh. Nhóm và phân trang trước, lấy kết quả từng lượt cả ngoài khoảng. S09 mở lượt n+1 là kết quả bị trả của S08 lượt n. Đối soát với ví dụ file 04.
- Cron sáu trường theo Asia/Ho_Chi_Minh, lưu giờ UTC. Quét mỗi 10 giây, khóa riêng lịch và đọc lại điều kiện. Nếu bỏ lỡ nhiều mốc, tạo một WO cho mốc cũ nhất rồi nhảy đến mốc đầu sau giờ hiện tại. Lưu WO và lần chạy tới cùng transaction. Mốc danh nghĩa và giờ tạo thật khác nhau. Hạn luôn bằng giờ tạo thật cộng số phút. L04 scheduledAt null và không làm đổi lịch. Giữ nguyên lịch sử khi sửa cấu hình.
- D01 và T02 dùng cùng tiêu chí quá hạn. Đếm với một thời điểm, bỏ hai trạng thái cuối và hạn null. Trả đủ nhóm 0. Không suy ra tổng từ trang hiện tại.
- Chỉ gửi tới máy đang liên kết đúng FT và có token. Gửi log theo eventId, ticketId, loại, đích đã che, kết quả và thời điểm. A08 thử theo ID dòng thiết bị. Không tạo bảng hoặc API để client đọc log. Người thử xem bằng chứng trên hai máy.
- Khi A05 đến muộn, khóa dòng cài đặt và kiểm registrationSeq trước mọi thay đổi. BE lưu registration_seq trên USER_DEVICES. Không xóa mốc khi gỡ, đăng xuất hoặc thay token. Trả 409 STALE_DEVICE_REGISTRATION khi số gửi lên nhỏ hơn hoặc bằng số đã nhận. Không cho phiên cũ tự thử với số mới.
- T10 kiểm tra mỗi ảnh JPEG/PNG tối đa 5 MiB và 20.000.000 pixel. Chỉ nhận objectKey xuất từ T09 cho đúng lượt. Thử E25 sau khi có B06, bao gồm trường hợp alarm làm tăng version giữa PUT và T10.

## 3. Khi một mốc chậm

Báo cho Ning chính xác mã API còn thiếu và mẫu nào dùng tạm. B01 chậm thì gắn nhãn fixture theo 04. B05 chậm vẫn chạy đường chữ nếu đã có T10/T11. B06 chậm vẫn xây A09 từ mẫu, không thay bằng T02. FCM chậm vẫn chạy vòng đời thật qua API và MOCK. Xác nhận trạng thái bằng kết quả thử từng lớp, không cộng dồn phần chưa chạy thành đã đạt.

---

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
