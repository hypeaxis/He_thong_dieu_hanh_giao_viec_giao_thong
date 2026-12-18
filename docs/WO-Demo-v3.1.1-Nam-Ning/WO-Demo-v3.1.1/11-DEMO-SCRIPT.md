# 11 · Kịch bản 10 phút cho Nam và Ning

## 1. Trước giờ demo

Nam kiểm tra BE v1.1.1, Ning kiểm tra app và client cùng API Contract v1.1.1. A05 có registrationSeq mới mỗi lần đăng ký. Không reset bộ đếm khi chạy đợt tiếp theo. Dùng ảnh mẫu hợp lệ, tối đa 5 MiB và 20.000.000 pixel mỗi ảnh. Để riêng ca đảo thứ tự A05, alarm xen sau PUT và các lệnh thử lỗi khỏi WO chính.

Nam kiểm tra API, bucket, lịch chạy thật, trạng thái dữ liệu và log sự kiện. Ning mở hai phiên web riêng ADMIN và CD, hai Android đăng nhập FT A và B. Kiểm tra quyền thông báo và camera, thử một ảnh nhỏ, A06 đúng hai liên kết và A08 tới từng máy. Tắt các lịch thử khác thuộc đợt demo nếu có quyền để không làm nhiễu phép đo. Không xóa dữ liệu lịch sử.

Chuẩn bị một lịch **đang tắt** tên “Kiểm tra nguồn BTS”, P3, FT A, 60 phút. Ngoài giờ trình diễn cần có bằng chứng chạy theo mốc thật E21. Chọn mã đợt riêng, ví dụ DEMO-R01, ghi ticketId chính sau N01. Đặt hạn xử lý sau giờ hiện tại 2 giờ. Mỗi bước sau lấy version từ phản hồi vừa nhận. Không gửi thêm alarm vào WO chính giữa chừng.

## 2. Đường đi chính

| Thời gian | Người thao tác | Việc thực hiện và điểm cần chỉ ra |
|---|---|---|
| 00:00–00:45 | Ning, ADMIN | Dashboard và Nhân viên. Chỉ hai máy thuộc hai FT. Tách A08 thử khỏi thông báo nghiệp vụ |
| 00:45–01:20 | CD | N01 với GNOC, POWER_FAIL, BTS_HN_01, MAJOR, mã ticket mới và alarm A1. Hiện P2, Chờ CD, chưa có hạn |
| 01:20–02:00 | CD và A | T04 giao A, nhập hạn. A nhận thông báo, B không nhận. Chạm mở đúng WO |
| 02:00–02:45 | A rồi CD | T05 “Ngoài địa bàn”. A mất việc, web cập nhật. CD giao B, giữ hạn cũ, B nhận thông báo |
| 02:45–04:15 | B | Nhận, tạm dừng “Chờ cấp điện”, tiếp tục. Nộp mô tả “Đã kiểm tra nguồn”. Web hiển thị Chờ phê duyệt |
| 04:15–05:10 | CD | Không duyệt, lý do “Cần ảnh cầu dao”, chọn lại B. B nhận thông báo và thấy lý do |
| 05:10–06:30 | B | Bấm Tiếp nhận lần nữa, chụp một ảnh và nộp chỉ ảnh. Đợi PUT thành công. Web hiển thị ảnh lượt mới trên lời giải trình cũ |
| 06:30–07:15 | CD | Xem ảnh rồi duyệt đóng. B nhận CLOSED. Chỉ ra lịch sử đúng người và lý do |
| 07:15–08:10 | ADMIN | Bấm Chạy ngay trên lịch đã chuẩn bị. WO mới giao A ngay, hạn 60 phút. Không nhấn Giao thêm |
| 08:10–08:50 | CD | Tạo tay một WO riêng có hạn, không chọn FT. Chỉ ra nguồn MANUAL đang chờ CD mà chưa gửi push |
| 08:50–10:00 | ADMIN hoặc CD | Mở A09 theo ngày giao của B, tìm đúng WO chính. Hai lượt, một lần không duyệt. Mở A để thấy lý do trả. Đối chiếu D01 và danh sách |

Thứ tự nộp chữ trước rồi ảnh sau theo chuỗi kiểm tra trong API Contract. Có thể thử ảnh trước trong ca ngoài demo. Hai lần nộp đều phải qua CD.

## 3. Sổ đối soát WO chính

| Version sau lệnh | Lệnh | Event | Lượt | Trạng thái sau | Đích push |
|---|---|---|---|---|---|
| 1 | N01 | CREATED | 0 | WAITING_CD | — |
| 2 | T04 | ASSIGNED | 1 | WAITING_FT | A |
| 3 | T05 | FT_REJECTED | 1 | WAITING_CD | — |
| 4 | T04 | ASSIGNED | 2 | WAITING_FT | B |
| 5 | T06 | ACCEPTED | 2 | IN_PROGRESS | — |
| 6 | T07 | PAUSED | 2 | PAUSED | — |
| 7 | T08 | RESUMED | 2 | IN_PROGRESS | — |
| 8 | T10 | COMPLETED | 2 | PENDING_APPROVAL | — |
| 9 | T11 not_ok | REASSIGNED | 3 | WAITING_FT | B |
| 10 | T06 | ACCEPTED | 3 | IN_PROGRESS | — |
| 11 | T10 | COMPLETED | 3 | PENDING_APPROVAL | — |
| 12 | T11 ok | APPROVED | 3 | CLOSED | B |

T09 và PUT giữa v10 và v11 không tạo event. Tổng WO chính có 12 event, 3 lượt, 2 evidence, 4 ý định push. Lịch Chạy ngay thêm một ASSIGNED cho A thuộc WO khác. Tạo tay chưa chọn FT không phát thông báo. Trong bộ dữ liệu không có thao tác khác, D01 tăng 3 WO tương ứng CLOSED, WAITING_FT, WAITING_CD. Ghi số tăng so với đầu buổi, không giả định tổng ban đầu bằng 0.

## 4. Xử lý sự cố và chạy lại

- Push chậm thì ghi giờ và kiểm tra log, cho FT kéo làm mới để tiếp tục. Trình bày rõ phần vận chuyển push chưa được xác nhận. Nếu nhận sai người, dừng thử, kiểm tra A06 và binding rồi chạy lại ca lỗi.
- Ảnh lỗi thì xin lại link và dùng ảnh nhỏ. Nếu buộc chuyển sang chữ phải chủ động bỏ ảnh, ghi phần ảnh chưa đạt và bổ sung ca thật sau.
- Xung đột thì đọc T03. Nếu WO bị thay đổi bởi thử nghiệm khác, giữ dữ liệu và dùng ID đợt mới. Không sửa DB để làm đẹp số liệu.
- Chạy lại E32 với mã nguồn ngoài, khóa tạo và khóa chạy ngay mới. Lưu thời gian, ID, traceId đã lọc, ảnh chụp hoặc video được phép, ghi rõ mode. Bản ghi dự phòng là minh họa của lần chạy đã ghi, không thay cho bằng chứng buổi hiện tại.

---

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
