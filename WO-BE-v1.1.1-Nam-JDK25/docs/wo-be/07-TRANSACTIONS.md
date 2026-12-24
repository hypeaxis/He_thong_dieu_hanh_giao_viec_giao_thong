# 07 · Ranh giới giao dịch, truy vấn và xử lý cạnh tranh

Dùng cùng [ma trận S01–S10](./05-STATE-MACHINE.md) cho mọi nguồn. Tên hàm dưới đây là hợp đồng nội bộ đề xuất. Không tạo một luồng cập nhật status riêng cho lịch hoặc alarm.

## 1. Cổng truy cập Oracle

| Repository hoặc projection | Phương thức cần có | Điều kiện quan trọng |
|---|---|---|
| AppUserRepository | findByUsername, findActiveById, findActiveFtById, findFtIncludingInactive | Không dùng userId trong request để suy ra actor |
| UserDeviceRepository | findBindingForUpdate, findConflictingBindings, listActiveTargets | Khóa dòng theo id tăng nếu có nhiều dòng, so registrationSeq trước khi ghi theo file 06 |
| WorkOrderRepository | lockById, lockBySourceKey, findByCreationKey, findVisibleById, searchVisible | Lock dùng PESSIMISTIC_WRITE. Khi khóa kiểm tra lại actor và trạng thái trên dữ liệu mới nhất |
| WoEventRepository | append, listByTicketOrderByWoVersion, lastReassignment | Không update hoặc delete event cũ |
| WoEvidenceRepository | save, existsForTurn, listVisible | Unique cặp WO và lượt. FT chỉ đọc bằng chứng của chính mình sau khi kiểm tra quyền WO |
| AlarmRepository | findByTicketAndExternalId, listByTicketOrderByReceivedAtAndId | Chỉ tìm trong WO, không gộp theo mã + đối tượng |
| HistoryQueryRepository | pageAssignedTickets, loadTurnsAndOutcomes | Nhóm và phân trang trước, tải các lượt và kết quả theo lô, xem file 09 |
| WorkScheduleRepository | findDueIds, lockById, list | Quét ID trước, mỗi ID có giao dịch riêng và đọc lại điều kiện |
| SummaryProjection | countAt | Tổng hợp tại một thời điểm UTC cho D01 |

Khi dùng Spring, đặt phương thức transaction trên bean được gọi qua proxy hoặc dùng TransactionTemplate. Không trông cậy vào lời gọi nội bộ cùng object để tạo giao dịch mới. Xử lý exception unique **bên ngoài** transaction đã thất bại. Không tiếp tục ghi trên persistence context đã rollback.

## 2. T01 và L04 — chống gửi lặp

### Định nghĩa khóa

- Header Idempotency-Key là UUID. Chuẩn hóa UUID về chữ thường. `creation_key` có dạng `T01:20:uuid` hoặc `L04:10:uuid`, số giữa là ID actor. Đây là hai không gian khóa tách biệt. Khóa giữ cùng bản ghi WO, không hết hạn theo Redis.
- `creation_hash` là SHA-256 dạng 64 ký tự hex trên JSON UTF-8 đã chuẩn hóa. Dùng cùng mapper ở mọi lần, các thuộc tính theo thứ tự cố định dưới đây, không thụt dòng. Thời điểm về UTC độ chính xác microsecond. Chuỗi nghiệp vụ trim biên. Tùy chọn vắng ghi null. Không đưa timestamp sinh tự động hoặc ID mới vào hash.
- T01 dùng title, description, targetObject, priority, dueAt, ftUserId. L04 dùng scheduleId. Trường hợp lặp L04 sau khi lịch đổi vẫn trả WO tạo bởi lần đầu.

```json
{"title":"Kiểm tra nguồn","description":null,"targetObject":"BTS_HN_01","priority":"P2","dueAt":"2026-12-21T04:00:00.000000Z","ftUserId":31}
```

### Thứ tự xử lý

1. Xác thực, quyền, định dạng, khóa và hash. Tìm theo creation_key. Trùng hash trả 200 WO hiện tại. Khác hash trả 409 KEY_REUSED. Không tạo mới trong cả hai nhánh.
2. Khi chưa thấy khóa, mở giao dịch ghi. L04 khóa lịch, kiểm tra lại khóa chống lặp, lấy cấu hình và kiểm tra FT hiện tại. T01 kiểm tra dueAt trong tương lai và FT còn hoạt động nếu đã chọn. Replay cùng dữ liệu được trả trước khi xét hạn đã qua.
3. Cấp ID và mã, gán nguồn, khóa và hash. Chốt createdAt một lần. T01 lấy hạn request. L04 lấy createdAt cộng số phút cấu hình. Chèn WO trước event để thỏa FK. S01 v1 lượt 0, S02 v2 lượt 1 cùng transaction nếu có FT hợp lệ. L04 xử lý FT bị khóa theo [file 09](./09-ALARMS-SCHEDULES.md). Lỗi ghi phải rollback cả WO và các event.
4. Flush, commit, trả 201. Nếu xung đột đúng UK_WO_CREATE, rollback rồi mở giao dịch đọc mới, áp dụng bước 1. Hai lệnh đồng thời cùng nội dung phải trả một 201 và một 200 với cùng ticketId.
5. Không nhầm xung đột mã WO, lỗi FK, lỗi dữ liệu hoặc sự cố Oracle với replay hợp lệ. Nếu không tìm được dòng đã thắng sau rollback, trả lỗi có traceId và điều tra trước khi retry.

## 3. Cập nhật WO đã tồn tại

```text
Cổng HTTP
  → parse, principal, role, validate hình dạng
  → chuẩn bị ngoài transaction nếu có ảnh
  → mở transaction, khóa WO theo ID
  → kiểm tra quyền sở hữu → version → trạng thái → điều kiện nghiệp vụ
  → xác định action từ route, actor và decision
  → đổi trạng thái, tăng version, ghi event tương ứng
  → S03 hoặc S10 ghi closed_at. S08 dừng ở PENDING_APPROVAL
  → tạo ý định gửi trong transaction, đăng ký xử lý sau commit
  → flush, commit, trả DTO của kết quả cuối
```

| Lệnh | Quy tắc ghi bổ sung |
|---|---|
| T04 | Chỉ từ WAITING_CD. Chọn FT hoạt động, ghi cdUserId, tăng lượt. Nếu chưa có hạn phải lưu dueAt tương lai. Đã có hạn thì cấm truyền lại. |
| T05 | CD ghi cdUserId và đóng từ chối. FT ghi actor và ft_user_id cũ trong event rồi xóa FT của WO. Giữ lịch sử CD gần nhất. |
| T06–T08 | Không đổi chủ hay lượt. PAUSED chỉ có thể resume. |
| T09 | Kiểm tra đọc, không chuyển trạng thái hoặc tăng version. T10 phải xác nhận lại dù T09 đã qua. |
| T10 | Chèn đúng một evidence cho lượt, ghi S08, commit cùng WO. Chờ CD, không phát push đóng. |
| T11 | CD được duyệt độc lập với người giao. not_ok là một S09. ok là S10. Ghi CD ra quyết định. Không gọi thêm T04. |
| N01 | Tìm theo cặp nguồn và ticket. Nếu tồn tại, khóa WO trước khi đọc hoặc sửa alarm. Không dùng version từ bản tin nguồn. |

**Khóa lâu** — Đặt ngưỡng thử 5 giây ở tầng truy vấn hoặc transaction, xác minh thật bằng hai connection Oracle. Khi hết thời gian chờ khóa hoặc phát hiện deadlock, rollback và trả 503 WRITE_BUSY với traceId. Không tự coi là đã áp dụng. Kiểm tra kết quả trước khi thử lại, giữ nguyên khóa với T01/L04. Mã này phải có trong OpenAPI của các lệnh ghi liên quan.

### Tình huống nghiệm thu cạnh tranh

| Hai thao tác | Trạng thái lúc đầu | Kết quả duy nhất chấp nhận |
|---|---|---|
| Hai CD giao A và B cùng version | WAITING_CD | Một S02, một FT đích, một lệnh còn lại 409 |
| Hai T10 cùng phiên bản | IN_PROGRESS | Một evidence, một S08, chờ CD, lần sau nhận 409 |
| T05 của FT cũ sau chuyển B | WAITING_FT của B | 404 trước khi trả version |
| T11 ok và not_ok | PENDING_APPROVAL | Một S10 hoặc S09, lệnh còn lại 409, không phát hai loại push |
| N01 cùng khóa nguồn, alarm khác nhau | Chưa có WO | Một S01, hai dòng alarm, một WO |
| A05 của A số 11 và của B số 12 cùng deviceId | Mốc 10 | Cuối cùng máy thuộc B ở mốc 12. Nếu 12 commit trước thì 11 trả 409, không gỡ token B |
| N01 thêm alarm sau PUT rồi T10 mang version cũ | IN_PROGRESS | 409 VERSION_CONFLICT, không có evidence hay S08 cho lần lỗi. Sau xác nhận gửi lại còn đúng một lần nộp |
| L04 trùng khóa trên hai scheduleId | Chưa có WO theo khóa | Một WO, lần kia 409 KEY_REUSED |

## 4. Truy vấn và kết quả

- T02 dùng cùng predicate cho items và total. Với FT luôn AND điều kiện ft_user_id trước phân trang. Không lọc sau khi tải một trang. Chỉ cho sort theo whitelist của file 04. Không đưa giá trị do người gọi truyền vào chuỗi ORDER BY.
- T03 trả một WoDetailDto, không phân trang hoặc sort theo query. Nếu có page, size, sort thì trả 400 BAD_REQUEST. Trả đủ ba mảng theo quyền, không bọc Page. T03 đọc WO và kiểm tra quyền trước khi lấy dữ liệu con hoặc cấp URL. Đọc theo nhóm riêng, không join đồng thời ba danh sách một-nhiều. Đảm bảo snapshot nhất quán bằng cách đọc version đầu và cuối bằng projection truy vấn DB mới. Nếu đổi, thử dựng lại một lần, kiểm tra quyền lại. Khi vẫn thay đổi trả 409 VERSION_CONFLICT nếu còn quyền.
- T03 hiển thị lastReworkReason của S09 trong chính lượt hiện tại, chỉ ở WAITING_FT, IN_PROGRESS hoặc PAUSED. Không lẫn lý do tạm dừng. Lượt đã nộp hoặc giao mới qua S02 thì null.
- A09 không lọc theo FT hiện tại của WO. Dùng S02 và S09 để xác định lượt, ghép kết quả theo [file 09](./09-ALARMS-SCHEDULES.md). D01 dùng cùng thời điểm UTC khi đếm.
- Kiểm tra SQL bằng logging cấu trúc trong môi trường test, tắt bind values nhạy cảm. Nếu cần nhiều hơn một truy vấn cho trang T02, số truy vấn không được tăng tuyến tính theo số WO.

## 5. Bằng chứng B04–B07

Ghi mã WO, phiên bản trước/sau, chuỗi sự kiện, hạn, ưu tiên và số lệnh gửi cho mỗi ca. Thử ép lỗi chèn WO_EVENTS trong integration test riêng để chứng minh cả WO, alarm mới hoặc evidence cùng rollback. Xem [test plan](./12-TEST-PLAN.md).

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
