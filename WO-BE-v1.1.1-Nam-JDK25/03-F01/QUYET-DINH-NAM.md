# Quyết định của Nam cho vòng F01

**Trạng thái = ĐÃ CHỐT · 22/12/2026**

Nam đã đồng ý cả tám mục D1–D8 theo đề xuất. Muốn đổi mục nào về sau thì sửa cột "Chốt" và ghi ngày đổi. Phiếu này không thay cho xác nhận C01–C09 của Ning.

| Mã | Câu hỏi | Chốt | Căn cứ |
|---|---|---|---|
| D1 | Thứ tự kiểm lỗi của T04, T05, T07, T09, T10, T11, L03 | Theo bảng "Thứ tự chung" bên dưới | `05-STATE-MACHINE.md` mục 6. File 07 và 08 mô tả khác thứ tự, file 05 được ưu tiên |
| D2 | `expectedVersion` vắng, null hoặc nhỏ hơn 1 | 422 `VALIDATION_ERROR` ngay, trước 404 | File 04 mục 8 quy tắc 5. Không có version thì không so được |
| D3 | Gửi quá 5 ảnh | T10: 422 `INVALID_IMAGE` tại `imageKeys`. T09: 0 hoặc quá 5 tệp trả 422 `VALIDATION_ERROR` tại `files` | T10 theo file 04 (điều kiện ảnh) và R01 BE-002. T09 chưa có tài liệu nào ghi rõ |
| D4 | Sai `Content-Type` ở request có body | 400 `BAD_REQUEST` | Bảng lỗi file 04 không có 415, nên dùng 400 để không đổi hợp đồng |
| D5 | A05 thiếu hẳn khóa `pushToken`; L03 gửi trường bằng null; A02 gửi cặp trắng hoặc thiếu một nửa | Cả ba trả 422 `VALIDATION_ERROR` tại đúng trường | File 04 mục 3 và mục 8 quy tắc 1, 4, 5. R01 chấp nhận 400 hoặc 422 |
| D6 | WO kẹt khi FT không phản hồi hoặc bị khóa | Không thêm API ở v1.1.1. Ghi vào "Hạn chế đã biết" của README, xét ở bản sau | Ma trận S01–S10 không có bước thu hồi |
| D7 | Điểm quay lui giữa các lô | Sao chép ra `D:\EPASS\wo-be-baseline\F01\`. AI không commit | Giữ đúng giới hạn của prompt 03 |
| D8 | Enum lạ trong query, ví dụ `T02?status=ABC` | 400 `BAD_REQUEST`. Enum lạ trong JSON vẫn là 422 | File 04 mục 8 quy tắc 5 không tách hai trường hợp. Xếp query cùng nhóm với `sort` ngoài danh sách, vốn đã là 400 |

## Thứ tự chung

| Bước | Kiểm tra | Lỗi |
|---:|---|---|
| 1 | Phiên đăng nhập, vai trò | 401, 403 |
| 2 | JSON, kiểu dữ liệu, trường thừa, ID trên path, header. Gồm cả T11 `ok` gửi kèm `reason` hoặc `ftUserId` | 400 |
| 3 | `expectedVersion` có mặt và từ 1 trở lên. Enum của JSON nằm ngoài danh sách | 422 |
| 4 | Khóa dòng, tìm WO hoặc lịch trong phạm vi người gọi | 404 |
| 5 | So `expectedVersion` | 409 `VERSION_CONFLICT` |
| 6 | Trạng thái hiện tại cho phép thao tác | 409 `INVALID_STATE` |
| 7 | Nghiệp vụ: lý do, hạn, FT đích, `decision`, mô tả, ảnh, danh sách tệp, L03 có trường null hoặc không có gì để sửa | 422 |

L03 không có bước 6. T09 và nhánh có ảnh của T10 kiểm bước 4–6 trước khi đụng Redis hoặc MinIO. T10 kiểm lại bước 4–6 dưới khóa khi ghi.

`decision` của T11 là chuỗi nên giá trị lạ được kiểm ở bước 7, không phải bước 3.
