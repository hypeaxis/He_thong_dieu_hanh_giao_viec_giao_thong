# Backend WO · Bộ tài liệu giao việc cho Nguyễn Xuân Nam

**BE v1.1.1 · 18/12/2026 · Đi cùng WO Demo v3.1.1 và API Contract v1.1.1.** Nam phụ trách server. Dùng đủ 15 file trong thư mục này.

**Repo hiện tại** — work-order-backend, package com.paul.work_order_backend, Java 25 và Boot 4.2.1. Xem [file 02](./02-ARCHITECTURE.md). Nam bắt đầu review bằng prompt 02 trong gói ngoài repo.

**Trước khi làm B01** — Đối chiếu [04 · API Contract](./04-API-CONTRACT.md) với bản rời mới và bản chung. Gửi Ning phần thay đổi, thay mẫu A05 và kiểm tra cả C07–C09. Ghi ngày và phản hồi C01–C09 vào CHANGELOG. Không ghi đã duyệt nếu chưa có phản hồi.

**Điểm đổi cần triển khai cùng đợt** — A05 bắt buộc registrationSeq và có lỗi 409 STALE_DEVICE_REGISTRATION. App cũ thiếu trường này sẽ bị từ chối. Oracle thêm một cột trên USER_DEVICES. T10 chặn ảnh quá 20.000.000 pixel dù dung lượng hợp lệ. Chỉ T02 phân trang trong cặp T02/T03. Chuẩn hóa kiểu ID, cấu hình JWT, dữ liệu thử và mốc bàn giao. Kiểm tra Q05, Q11, Q18, Q19 và Q28 theo hướng dẫn mới.

**Giữ nguyên** — 26 API, 7 bảng nghiệp vụ, 7 trạng thái, 10 chuyển đổi. CD duyệt mọi WO. Giữ 35 ca BE bắt buộc, Q36 có điều kiện. QA chung kiểm tra E01–E32 riêng.

**Sau triển khai** — Đọc docs/PROGRESS.md và kiểm chứng đầu ra thực tế. File 14 dành cho giai đoạn triển khai. Hướng dẫn dưới đây áp dụng nếu cần bắt đầu lại trên repo khác.

## 1. Dùng ngay

1. Sao chép nguyên 15 file vào `docs/wo-be/` của repo Backend. Có thể giữ nguyên thư mục hiện tại nếu thay đường dẫn trong prompt. Không cần đính kèm v2, bộ v3 hoặc hội thoại.
2. Mở AI tại đúng thư mục dự án. Dán prompt phù hợp ở [file 14](./14-PROMPT-BE.md). Nếu AI hạn chế ngữ cảnh, giao một mốc B mỗi lần và giữ báo cáo PROGRESS.md để tiếp tục.
3. Đọc kết quả B01 trước. Kiểm tra AI có đủ 26 operationId và ghi đúng ba quy tắc tại mục 2. Sau B02 kiểm tra Maven, Docker, Oracle và MinIO thực sự chạy được.
4. Chỉ công nhận đạt theo báo cáo kiểm thử có bằng chứng. Không cần đợi Firebase để bắt đầu. FCM thật đánh giá riêng.

## 2. Ba điều dễ làm sai nhất

| Tình huống | Kết quả đúng |
|---|---|
| FT gửi chỉ chữ hoặc chỉ một ảnh | Đều hợp lệ. Không có cả hai trả 422. Khi có ảnh phải xác minh key thật thuộc lượt hiện tại. |
| Hai sự cố cùng mã và đối tượng nhưng ID ticket ngoài khác nhau | Hai WO riêng. Cùng cặp hệ thống nguồn và ID ticket thì đúng một WO suốt vòng đời, kể cả khi đã đóng hoặc bị từ chối. |
| CD không duyệt bằng chứng | T11 với not_ok, lý do, FT đích. Chỉ một lệnh, tăng lượt, FT phải nhận lại. Không gửi tiếp T04. |

## 3. Thứ tự đọc khi cần một việc cụ thể

| File | Câu hỏi được giải quyết |
|---|---|
| [01 · Phạm vi và nghiệp vụ](./01-SCOPE.md) | Nam chịu trách nhiệm đến đâu, ai làm gì, việc nào để sau? |
| [02 · Maven, package, lớp Java](./02-ARCHITECTURE.md) | Dùng dependency nào, phiên bản nào, chia lớp và code ở đâu? |
| [03 · Oracle và Flyway](./03-DATABASE.md) | 7 bảng, kiểu dữ liệu, khóa, sequence, migration, seed và truy vấn đối chiếu nào? |
| [04 · Hợp đồng REST](./04-API-CONTRACT.md) | 26 endpoint, DTO, operationId, JSON mẫu, status và lỗi như thế nào? |
| [05 · State machine](./05-STATE-MACHINE.md) | 7 trạng thái, 10 chuyển đổi, sự kiện và version tăng ra sao? |
| [06 · Auth, thiết bị và gửi push](./06-AUTH-DEVICES-PUSH.md) | JWT, quyền, đổi chủ, token cũ, MOCK và FCM xử lý thế nào? |
| [07 · Giao dịch và tranh chấp](./07-TRANSACTIONS.md) | Khóa dòng nào, lúc nào commit, retry hoặc trả 409? |
| [08 · Bằng chứng và MinIO](./08-EVIDENCE-MINIO.md) | Cấp link, kiểm ảnh, chống dùng nhầm lượt và dọn file lỗi thế nào? |
| [09 · Alarm, lịch sử FT, lịch và dashboard](./09-ALARMS-SCHEDULES.md) | Nhận lặp, nâng ưu tiên, tính thời gian từng lượt, chạy bù và thống kê |
| [10 · Kiểm tra môi trường](./10-ENVIRONMENT.md) | Dựng Docker, JDK, profile, seed, biến môi trường và chẩn đoán thế nào? |
| [11 · Kế hoạch triển khai](./11-IMPLEMENTATION.md) | 8 mốc, 32 bước. Mỗi bước cần gì, làm gì và bàn giao gì? |
| [12 · Kiểm thử](./12-TEST-PLAN.md) | Q01–Q35 bắt buộc, Q36 có điều kiện, cách xác minh concurrency ra sao? |
| [13 · Luồng Postman](./13-POSTMAN-FLOWS.md) | Cách kiểm tra server từ lúc đăng nhập đến đóng WO bằng HTTP? |
| [14 · Prompt cho AI](./14-PROMPT-BE.md) | Giao trọn gói, chỉ kiểm tra, khôi phục phiên hoặc giao một mốc thế nào? |

## 4. Mốc bàn giao

| Mốc | Kết quả nhìn thấy | Tài liệu ưu tiên |
|---|---|---|
| B01 | Hợp đồng REST và JSON mẫu | 01, 04, 05 |
| B02 | Build Java, Compose, Oracle, Redis, MinIO | 02, 03, 10 |
| B03 | Đăng nhập bốn phiên, đăng ký máy và thử push | 04, 06 |
| B04 | Tạo, giao, nhận, từ chối và tạm dừng | 05, 07 |
| B05 | Hoàn thành bằng chữ hoặc ảnh, duyệt và giao lại | 05, 08 |
| B06 | Nhận cảnh báo, chống trùng và truy vấn lịch sử FT | 07, 09 |
| B07 | Lịch và thống kê | 03, 09 |
| B08 | Build sạch, kiểm thử, Postman và hồ sơ bàn giao | 06, 10, 12, 13 |

Thứ tự mặc định B01 đến B08. Sau B04, B07 có thể thực hiện khi B05 hoặc B06 còn vướng. Không chờ credential FCM để làm các bước MOCK. Không dùng một lần chạy Postman thành công để thế cho kiểm thử cạnh tranh trên Oracle.

## 5. Mức sẵn sàng và quyết định kỹ thuật

- **Đã chốt với Nam** — Điều kiện bằng chứng, khóa nhận diện, không mở lại WO cuối, môi trường demo và phạm vi BE ở file 01. Những điểm tích hợp tại 04 cần Ning xác nhận tính tương thích. Mọi thay đổi quyết định của Nam phải được Nam đồng ý.
- **Mặc định đề xuất** — Một ứng dụng Spring Boot 4.2.1 với Java 25. Dùng Oracle, profile demo/it, Spring Security, JWT, MinIO, Redis, Firebase Admin và bộ ghi MOCK. Các phiên bản cụ thể trong file 02 cần kiểm tra khi build. Cổng và tên package có thể ánh xạ theo repo hiện có.
- **Chưa xác minh** — Khi kiểm tra máy lập tài liệu, JAVA_HOME trỏ sai JDK và Docker CLI chưa kết nối được Engine. Hướng xử lý ở file 10. Chưa có cấu hình Firebase. Không cam kết đủ 5 ngày trước khi B02 có kết quả.
- **Ranh giới nghiệm thu** — Kết quả MOCK chỉ xác minh server chọn đúng đích và phát yêu cầu. Kết quả FCM thật chỉ xác nhận nhà cung cấp tiếp nhận hoặc trả lỗi. Không yêu cầu màn hình, máy thật hay dự án khác để chấm kết quả Backend MOCK.

Gặp mâu thuẫn, giữ quyết định ở file 01. File 05 là chuẩn cho chuyển trạng thái, 04 cho giao tiếp, 03 cho dữ liệu. Nếu quyết định ảnh hưởng hợp đồng dùng chung hoặc có nguy cơ mất dữ liệu, nêu rõ tình huống và tiếp tục phần độc lập. Không tự đổi thiết kế đã chốt.
