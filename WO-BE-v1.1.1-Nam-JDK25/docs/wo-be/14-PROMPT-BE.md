# 14 · Prompt cho AI Backend và cách tiếp tục qua nhiều phiên

**BE v1.1.1** — Dùng khối 2 khi đang rà hợp đồng. Chỉ dùng khối 1 khi Nam giao triển khai sau khi thống nhất file 04. Đặt toàn bộ thư mục vào `docs/wo-be/` của repo trước khi giao việc, hoặc thay đường dẫn trong prompt bằng đường dẫn thực. Chỉ dùng khối 1 khi muốn bắt đầu triển khai. Để chỉ rà soát trước, dùng khối 2.

## 1. Giao trọn phần Backend

```text
Tôi là Nguyễn Xuân Nam, phụ trách Backend của hệ thống giao việc và cảnh báo. Hãy triển khai phần server trong repo hiện tại theo bộ tài liệu docs/wo-be/. Không cần đọc hội thoại cũ. Đọc 00-START-HERE.md trước, sau đó đọc đủ 01–13. File 14 có mẫu báo cáo.

Bạn phụ trách Java Spring Boot 4.2.1, Java 25, Oracle, Flyway, Redis, MinIO, Spring Security, JWT, scheduler, API REST, Swagger, gửi thông báo phía server, kiểm thử và tài liệu chạy. Chỉ làm Backend. Không tạo dự án giao diện, không làm phần nhận thông báo ngoài server, không chờ dự án khác. Mọi vai trò đều thử bằng HTTP.

Đầu tiên, đọc hướng dẫn repo, xem git status nếu có, kiểm tra pom, cấu trúc và môi trường. In ngắn gọn bảng ánh xạ thư mục, tình trạng phụ thuộc và điểm vướng. Sau đó vào B01 ngay, không dừng ở việc lập lại kế hoạch. Với repo có sẵn, giữ thay đổi của người dùng. Với repo trống, dùng cấu trúc file 02. Chỉ sửa src/, pom.xml, Maven Wrapper, infra/, contracts/, tài liệu chạy và kiểm thử của Backend hoặc vị trí tương đương đã ánh xạ. Giữ nguyên bộ hướng dẫn docs/wo-be/.

Dùng file 11 làm checklist B01.1 đến B08.4. Thực hiện theo thứ tự phụ thuộc. B01 phải có OpenAPI 3.0.3 info.version 1.1.1 cho 26 operationId đúng file 04 cùng fixture hợp lệ và lỗi. Dùng file 03 cho đúng 7 bảng và migration. File 05 là nguồn duy nhất quyết định chuyển trạng thái. File 06–09 quy định bảo mật, giao dịch, ảnh, alarm, lịch sử FT, lịch và dashboard. Không tự đặt trường API, trạng thái hay workflow khác.

Giữ một WO cho mỗi cặp nguồn và ID ticket kể cả sau khi kết thúc. Khác ID vẫn độc lập. Alarm mới chỉ nâng ưu tiên nếu nặng hơn. T01 bắt buộc hạn, T04 chỉ nhập khi chưa có. Lịch và Chạy ngay lấy hạn từ giờ sinh thực tế, giao ngay FT đã cấu hình nếu còn hoạt động. T10 chấp nhận mô tả hoặc ít nhất một ảnh. CD duyệt mọi WO. Không duyệt thì một S09, tăng lượt và nhận lại. A09 tính theo từng lượt giao, quy lần bị trả cho người nộp. T03 giới hạn bằng chứng theo chủ. Không thêm API báo hết alarm, tự duyệt hay đồng bộ ngược. Kiểm tra quyền, version, trạng thái, ghi event theo file 05, push sau commit. Chạy kiểm thử cạnh tranh trên Oracle thật.

Bản này đi với kế hoạch chung v3.1.1 và Contract v1.1.1. Chỉ T02 phân trang trong cặp T02/T03. A05 yêu cầu registrationSeq lưu ở USER_DEVICES. Chặn số cũ trước khi sửa token. A02 kiểm bindingId. T10 giới hạn ảnh 20.000.000 pixel và 5 MiB mỗi tệp. Chạy các nhánh Q05, Q11, Q18/Q28, Q19 theo file 12. Dùng JWT_SECRET_BASE64. Giữ nguyên ID nguồn dạng chuỗi. Báo riêng test từng phần theo phụ thuộc ở file 11, không báo PASS khi mới chạy một nhánh.

Mặc định PUSH_PROVIDER=MOCK. Chưa có Firebase. Không tạo tài khoản, không dùng dịch vụ thật hay gửi push thật khi chưa có quyền và token thử. B08 vẫn làm adapter FCM, stub và kiểm tra cấu hình lỗi. Nếu thiếu Firebase, chỉ Q36 bị chặn vì lý do này. Không tự đổi stack, không dùng H2 để chứng minh Oracle, không đổi sang lưu ảnh trên đĩa để tính đạt MinIO.

Tự kiểm tra, sửa sai và chạy lại sau từng mốc. Dùng file 12 cho test, file 13 cho Postman. Lưu tiến độ tại docs/PROGRESS.md hoặc vị trí tương đương trong repo. Không bịa kết quả. Phân biệt đã viết, đã build, đã chạy test và đã gọi nhà cung cấp. Báo bằng chứng thật theo mẫu file 14. Tiếp tục các phần độc lập nếu có phần bị chặn.

Không đọc hoặc in bí mật không cần thiết, không commit tệp môi trường thật, không xóa dữ liệu có sẵn, không reset repo, không push hay deploy. Nếu cần quyết định phá tương thích, quyền quản trị hoặc tác động dữ liệu ngoài môi trường thử, dừng đúng phần đó và nêu câu hỏi cụ thể. Những lựa chọn thường lệ đã có mặc định thì áp dụng và ghi lại.

Kết quả cuối phải gồm mã nguồn, Maven Wrapper, Compose, Flyway, seed demo, cấu hình mẫu, OpenAPI, fixtures, Swagger, collection và môi trường Postman trống bí mật, README chạy từ đầu, báo cáo Q01–Q36 và các hạn chế còn lại. Kiểm lại từ môi trường thử sạch trước khi kết luận.
```

## 2. Chỉ kiểm tra trước khi cho phép code

```text
Đọc docs/wo-be/00-START-HERE.md và toàn bộ các tài liệu còn lại. Chỉ rà soát Backend, chưa sửa file, chưa cài đặt, chưa chạy dịch vụ. Kiểm tra cấu trúc repo, phiên bản công cụ và phụ thuộc. Trả bảng B01–B08 gồm đầu vào đã có, còn thiếu, đường dẫn dự kiến, lệnh kiểm tra và rủi ro. Chỉ nêu câu hỏi có thể thay đổi quyết định nghiệp vụ hoặc ảnh hưởng dữ liệu có sẵn. Không thực hiện code trong lượt này. Liệt kê điểm C01–C09 chưa có xác nhận, không tự suy đoán đã chốt.
```

## 3. Tiếp tục một phiên đang dở

```text
Đọc bộ docs/wo-be/ và báo cáo PROGRESS.md của Backend. Đối chiếu với file thật, diff và kết quả kiểm thử còn lưu. Không xóa thay đổi cũ hoặc tích lại mọi ô theo lời báo cáo. Xác nhận mốc cuối có bằng chứng, tiếp tục từ bước nhỏ nhất còn thiếu theo file 11. Nếu hợp đồng thay đổi, chạy lại Q01. Nếu migration thay đổi, chạy lại Q02 trên schema thử. Ghi riêng phần bị chặn và tiếp tục phần độc lập.
```

## 4. Mẫu checkpoint bắt buộc

```text
Mốc và bước hoàn tất =
Revision hoặc danh sách file thay đổi =
Phiên bản hợp đồng =
Cấu hình thử (không chứa secret) =
Lệnh kiểm tra / mã thoát =
Test thực chạy / số pass, fail, skip =
Ca Q đã kiểm chứng và bằng chứng =
Ca NOT_RUN hoặc BLOCKED và nguyên nhân =
Sai lệch so với tài liệu và cách xử lý =
Trạng thái mốc (DONE, PARTIAL hoặc BLOCKED) =
Bước tiếp theo cùng điều kiện bắt đầu =
```

**Khi chỉ giao một mốc**, thêm câu “Chỉ thực hiện B01 và dừng sau khi báo cáo B01” vào cuối khối 1, thay mã mốc theo nhu cầu. Nếu đầu vào từ mốc trước chưa có, yêu cầu AI đánh dấu chính xác phần thiếu thay vì tự tạo kết quả giả.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
