# 05 · Ma trận trạng thái và tác dụng của từng lệnh

Mọi lệnh đi qua một dịch vụ chuyển trạng thái trong Spring Boot. Backend xác nhận danh tính, quyền và trạng thái ngay cả khi nhận lệnh từ script HTTP. Bảng này là chuẩn khi viết kiểm thử cho [API](./04-API-CONTRACT.md).

## 1. Bảy trạng thái

| Enum | Nhãn | Người có hành động tiếp theo |
|---|---|---|
| WAITING_CD | Chờ CD | CD giao hoặc từ chối |
| WAITING_FT | Chờ FT nhận | FT đang được giao nhận hoặc từ chối |
| IN_PROGRESS | Đang thực hiện | FT đang được giao tạm dừng hoặc nộp |
| PAUSED | Tạm dừng | Chính FT đó tiếp tục |
| PENDING_APPROVAL | Chờ phê duyệt | CD duyệt hoặc yêu cầu làm lại |
| CLOSED | Đã đóng | Không ai |
| REJECTED_BY_CD | Đã từ chối | Không ai |

## 2. Luật chuyển

Mỗi dòng thành công thêm một WO_EVENTS có `action` như cột thứ hai. Dấu “—” là không có trạng thái trước hoặc không có thông báo. Tất cả hành động của FT yêu cầu đúng chủ hiện tại. Tên mã sau cùng là loại push, không phải trạng thái bổ sung.

| Mã | Hành động | Từ | Người và điều kiện | Đến | Push |
|---|---|---|---|---|---|
| S01 | CREATED | — | CD tạo tay, SYSTEM sinh lịch hoặc SOURCE nhận ticket mới | WAITING_CD | — |
| S02 | ASSIGNED | WAITING_CD | CD giao FT hoạt động hoặc SYSTEM giao ngay trong S01 của lịch, phải có hạn | WAITING_FT | ASSIGNED |
| S03 | CD_REJECTED | WAITING_CD | CD ghi lý do | REJECTED_BY_CD | — |
| S04 | FT_REJECTED | WAITING_FT | FT ghi lý do | WAITING_CD | — |
| S05 | ACCEPTED | WAITING_FT | FT nhận | IN_PROGRESS | — |
| S06 | PAUSED | IN_PROGRESS | FT ghi lý do | PAUSED | — |
| S07 | RESUMED | PAUSED | FT tiếp tục | IN_PROGRESS | — |
| S08 | COMPLETED | IN_PROGRESS | FT nộp bằng chứng hợp lệ | PENDING_APPROVAL | — |
| S09 | REASSIGNED | PENDING_APPROVAL | CD gửi not_ok, lý do và FT đích hoạt động | WAITING_FT | REASSIGNED |
| S10 | APPROVED | PENDING_APPROVAL | CD gửi ok | CLOSED | CLOSED |

**Ngoài bảng** — Từ chối thao tác sai trạng thái bằng 409, sai vai trò bằng 403, WO ngoài phạm vi FT bằng 404, thiếu lý do hoặc bằng chứng bằng 422. Không thay đổi WO, lịch sử, nguồn hoặc thông báo. GET, tải ảnh, đăng ký máy và nhận thêm cảnh báo không tự sinh chuyển trạng thái.

## 3. Quy ước ghi dữ liệu đề xuất

- `version` khởi tạo bằng 1 sau S01, tăng một cho mỗi chuyển tiếp. Khi thêm alarm mới vào WO đã tồn tại, tăng thêm một cho mỗi thay đổi thực tế. Alarm đầu tiên thuộc S01, không tăng thêm. Không tăng cho bản tin trùng hoặc WO đã kết thúc. Số phiên bản không phải số sự kiện.
- `assignmentNo` bắt đầu bằng 0. S02 và S09 tăng một, gán FT mới và ghi CD thao tác nếu có, SYSTEM để cd_user_id null. S04 ghi FT cũ vào lịch sử rồi xóa `ftUserId`. Không tăng lượt khi resume. Đóng xong vẫn giữ FT cuối để xem việc đã đóng.
- Tạo tay có FT dùng S01 rồi S02 trong **một giao dịch**, trả phiên bản 2. FT không hợp lệ thì không tạo WO. S09 là **một** lần giao lại, không gọi thêm `assign`. Trả lý do và yêu cầu S05 ngay cả khi giao lại cho chính người cũ.
- S08 thêm một bản ghi bằng chứng cho lượt hiện tại, không sửa lượt trước. S09 không xóa ảnh cũ. Chỉ CD và ADMIN xem toàn bộ các lượt, FT xem bằng chứng mình nộp khi vẫn có quyền đọc WO. S09 số n ghi lý do trả lượt n−1.
- S03 và S10 ghi closedAt. Mọi bước lưu actor, thời điểm, from/to, số lượt và lý do nếu có. Không phát lệnh thay đổi nguồn.
- Thao tác thất bại giữa chừng phải hoàn tác toàn bộ thay đổi Oracle. Chỉ gửi push sau khi commit. Không tự chuyển trạng thái ngược nếu gửi thất bại.

## 4. Hạn và giao tự động theo lịch

| Điều kiện | Xử lý trong giao dịch |
|---|---|
| T01 không có FT | Bắt buộc dueAt > giờ server, S01 v1. Thiếu hạn hoặc hạn đã qua trả 422. |
| T04 với ALARM chưa có hạn | Bắt buộc dueAt > giờ server. Lưu hạn và giao cùng lúc. |
| T04 khi đã có hạn | Cấm gửi dueAt kể cả bằng giá trị cũ. Nếu có trả 422. Nếu bỏ thì được giao dù đã quá hạn. |
| Lịch đến hạn hoặc L04, FT còn hoạt động | Hạn = createdAt thực tế + durationMinutes. S01 và S02 cùng transaction, actor SYSTEM, WAITING_FT v2 lượt 1. Sau commit phát ASSIGNED đúng một lần. |
| FT của lịch đã bị khóa | S01 v1 lượt 0, WAITING_CD, FT null, reason SCHEDULE_FT_INACTIVE, có hạn, không push. Thiếu token không phải khóa tài khoản. |
| S04, S06, S07, S09 | Không đổi hạn. Nếu S04 sau S09 thì kết thúc lượt làm lại, giữ lý do ở lịch sử, không gắn vào lượt giao thường kế tiếp. |

Chỉ đường tạo SCHEDULED được phép gọi S02 với SYSTEM. T04 luôn yêu cầu CD. S08 luôn dừng ở PENDING_APPROVAL. Nếu hai lệnh duyệt đồng thời, lệnh còn lại phải đọc lại version sau khi khóa và trả 409. Không có kết quả đóng tự động.


## 5. Ví dụ đối chiếu lịch sử

Kịch bản chính tạo từ cảnh báo, không thêm cảnh báo giữa chừng.

`S01 → S02(A) → S04(A) → S02(B) → S05 → S06 → S07 → S08 → S09(B) → S05 → S08 → S10`

Kết quả là **12 sự kiện**, phiên bản 12, ba lượt giao, hai bản bằng chứng thuộc lượt 2 và 3, bốn yêu cầu thông báo nghiệp vụ gồm giao A, giao B, giao lại B và đóng cho B. Khi chỉ có một máy hoạt động cho mỗi FT, cần bốn lần nhắm thiết bị. Tách thông báo thử khỏi số đếm này.

## 6. Bộ kiểm tra thứ tự trước khi xử lý

1. Xác thực, role có quyền gọi route và cú pháp request. Sai cấu trúc JSON là 400.
2. Khóa dòng khi sẽ thay đổi dữ liệu. Tìm WO trong phạm vi chủ thể. Sai chủ hoặc không tồn tại cùng trả 404, không để lộ version.
3. Kiểm tra expectedVersion. Với dữ liệu cũ trả 409 VERSION_CONFLICT trước khi kiểm tra trạng thái. N01 dùng khóa nguồn riêng.
4. Kiểm tra phép chuyển từ trạng thái hiện tại. Đúng phiên bản nhưng sai trạng thái trả 409 INVALID_STATE.
5. Kiểm tra nghiệp vụ, lý do, FT đích và bằng chứng. Thiếu dữ liệu nghiệp vụ trên request đúng cấu trúc trả 422. T09/T10 có bước tiền kiểm trước I/O, T10 kiểm tra lại dưới khóa.
6. Chỉ sau các bước này mới ghi dữ liệu. Nếu thất bại sau khi ghi một phần, hoàn tác cả giao dịch. Gọi trực tiếp service nội bộ vẫn phải tuân thủ ma trận.

**Ca có khoảng trống phiên bản** — A1 tạo S01 v1, A2 cùng ticket nâng ưu tiên thành v2, gửi A2 lặp vẫn v2. S02 v3, S05 v4, S08 v5, S10 v6. Bảng sự kiện chỉ có v1, v3, v4, v5, v6.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
