# 01 · Phạm vi demo và quyết định nghiệp vụ v3.1.1

Nam phụ trách Java Spring Boot và hạ tầng. Ning phụ trách React web quản trị và ứng dụng React Native cho FT. ADMIN, CD dùng web. FT dùng Android. GNOC, NOCPRO chỉ là tên nguồn mẫu. SYSTEM và SOURCE chỉ xuất hiện trong lịch sử.

## 1. Chỗ cần bổ sung và chỗ cần giữ

Đối chiếu đặc tả Ning ngày 17/12/2026 với bản cũ. Dùng hợp đồng v1.1.1 làm chuẩn triển khai dự kiến. Phản hồi C01–C09 ghi theo biên bản thực tế. Quy tắc Nam chốt về bằng chứng và nhận diện ticket giữ nguyên.

| Điểm khác nhau | Cách xử lý trong bản này | Vì sao và cách chứng minh |
|---|---|---|
| Ning cần lịch sử FT, v3 chỉ có danh sách theo chủ hiện tại | Thêm màn thứ 9 và A09 | B mất quyền sau khi giao C nhưng lịch sử của B vẫn còn |
| Lịch cũ chờ CD | Chuyển sang S01 và S02 trong một giao dịch khi FT hợp lệ | Không cần bấm Giao sau L04. FT bị khóa vẫn có WO về CD |
| Hạn xử lý chưa thống nhất | T01 luôn có hạn, T04 chỉ bổ sung lúc thiếu, lịch tính từ giờ tạo thực tế | Ca bù lúc 09:30 thêm 60 phút hết hạn 10:30 |
| Ning giả định gộp theo mã và trạm | Giữ khóa duy nhất suốt đời theo sourceSystem và externalTicketId | Hai phiếu khác ID có thể là hai lệnh độc lập. Gộp làm mất dấu một phiếu |
| Ghi nhận cảnh báo bổ sung | Dùng alarms và receivedAt của T03. Chỉ nâng ưu tiên với alarm mới cùng ticket mở | Không tự tạo event đổi trạng thái. Nếu version đổi thì phải xem lại trước khi ghi |
| Mọi lượt bằng chứng | CD và ADMIN xem đầy đủ. FT chỉ xem của mình khi còn được đọc WO | FT mới nhận lý do cần sửa, không được nhận URL ảnh của người trước |
| Lỗi, upload, đăng xuất | Dùng fieldErrors[], uploads[].putUrl, bindingId, expectedVersion và Idempotency-Key của 04 | Tránh đặt sai trường, ghi đè thay đổi mới và gỡ nhầm liên kết |
| Máy X chuyển từ A sang B | A05 có registrationSeq tăng theo bản cài. A02 theo bindingId | Số 11 đến sau 12 bị từ chối kể cả khi JWT cũ vẫn hợp lệ. Không dùng lại số đã gửi |
| Tự động duyệt và báo trạng thái nguồn trong v3 | Hoãn cho demo này. CD xác nhận tất cả | Sau T10 còn chờ CD. Không có nút báo hết cảnh báo |
| Lưu kết quả push vào DB | Đề xuất dùng log có cấu trúc theo event và đích gửi trong demo | Không có API lịch sử push. Nếu sau này cần tra cứu bền vững, mở thay đổi riêng |

## 2. Ba điểm vào

1. **MANUAL** — CD nhập title, priority và hạn tương lai. Có thể thêm mô tả, đối tượng và FT hoạt động. Không chọn FT thì chờ CD. Chọn thì chờ FT ngay, có hai sự kiện. Không gọi giao thêm.
2. **ALARM** — N01 trong demo. Ticket mới tạo WO chờ CD, chưa có hạn. CD nhập hạn khi giao. CRITICAL → P1, MAJOR → P2, MINOR → P3, WARNING → P4. Gửi lại cùng alarm không tăng version. Khác alarm trên ticket mở thì gắn vào WO, tăng version một, giữ ưu tiên cao nhất. Sau CLOSED hoặc REJECTED_BY_CD luôn trả WO cũ. Không suy ra ID ticket từ mã hay trạm. Nếu nguồn thật chỉ có alarm thô, phải định nghĩa khóa với chủ nguồn trước khi nối.
3. **SCHEDULED** — ADMIN đặt tên, cron sáu trường theo giờ Việt Nam, ưu tiên, FT, số phút và bật/tắt. Lịch tắt vẫn cho Chạy ngay. FT còn hoạt động thì giao thẳng, kể cả khi thiếu token. FT mất hiệu lực thì chờ CD, giữ hạn, không gửi push. Lịch tự chạy có scheduledAt, Chạy ngay có scheduledAt null.

## 3. Diễn biến trên hai giao diện

| Lúc nào | Trên web | Trên thiết bị |
|---|---|---|
| Chờ CD | CD giao hoặc từ chối có lý do. ADMIN xem | Chưa có chủ, không xuất hiện |
| Chờ FT nhận | Xem FT và hạn | FT nhận hoặc từ chối kèm lý do. Trả việc thì mất quyền |
| Đang thực hiện | Xem tiến độ và lịch sử | Tạm dừng kèm lý do hoặc nộp |
| Tạm dừng | Hạn vẫn chạy | Chỉ tiếp tục |
| Chờ phê duyệt | CD duyệt hoặc chọn FT và lý do làm lại | Chỉ xem |
| Đã đóng | Xem lịch sử | FT cuối xem, không sửa |
| Đã từ chối | Xem lý do CD | Không còn việc trên máy |

Bằng chứng là mô tả có nội dung **hoặc** ít nhất một ảnh hợp lệ. Tối đa 5 ảnh JPEG/PNG, 5 MiB và 20.000.000 pixel mỗi ảnh. Một key sai làm hỏng cả lệnh có key đó. CD yêu cầu làm lại bằng đúng một T11 not_ok. Mặc định chọn FT cũ nếu còn hợp lệ, cho chọn FT khác. Tăng lượt và yêu cầu nhận lại. Không đổi hạn khi tạm dừng, trả hoặc làm lại.

## 4. Ranh giới

Thành công cần cả ba nguồn, chín màn web, năm phần mobile, timeline theo WO, báo cáo theo FT, ảnh thật và kiểm tra đích gửi trên hai Android. Kết quả chạy giả lập được báo riêng. Không mở rộng sang iOS, chấm KPI, AI duyệt, phân ca, nhắc hạn tự động, WebSocket, thao tác offline xếp hàng, tích hợp nguồn thật hoặc API quản lý ngoài 04. Khi thiếu dữ liệu cho một tính năng, ghi đề xuất và ví dụ cần thiết thay vì tự tạo endpoint.

---

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
