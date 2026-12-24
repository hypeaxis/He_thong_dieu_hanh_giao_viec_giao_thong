# 09 · Cảnh báo, lịch sử FT, lịch định kỳ và thống kê

## 1. N01 — nhận alarm

Dùng `AlarmIngressService.receiveAlarm` làm lớp điều phối không mở transaction bao ngoài. `AlarmTxService.ingest` xử lý từng lần thử trong giao dịch riêng. Với profile demo hoặc it, ADMIN và CD là người được quyền gọi. Ghi actor nghiệp vụ SOURCE trong S01, actorId null. Ghi ID tài khoản mô phỏng ở audit log kèm traceId, không đưa JWT vào log.

1. Kiểm tra trường bắt buộc theo file 04. Trim mã nguồn và chuyển hoa với Locale.ROOT. Trim biên các ID bên ngoài, giữ hoa thường. Từ chối giá trị trống. Giữ chuỗi số như `00042`, không parse sang số. Lấy priority theo [file 01](./01-SCOPE.md).
2. Có thể dùng khóa nhanh Redis `wo:ingest:{digest}` với digest trên mảng JSON hai phần tử sourceSystem và externalTicketId. Dùng [SET NX EX](https://redis.io/docs/latest/commands/set/) với giá trị ngẫu nhiên, TTL đề xuất 5 giây. Khi không giành được khóa, chờ ngắn tối đa 100 ms rồi kiểm tra Oracle như thường. Không coi Redis là bằng chứng alarm đã được nhận. Không xóa khóa người khác. Có thể để tự hết hạn.
3. Tra cặp nguồn và ID ticket trong Oracle trên mọi trạng thái. Nếu mới thì tạo ALARM, WAITING_CD, S01 v1 lượt 0, dueAt null, alarm đầu ACTIVE trong cùng giao dịch. Lưu raw_payload sau lọc, không lưu header.
4. Nếu đụng UK_WO_SOURCE, rollback giao dịch tạo. Mở giao dịch khác, khóa WO thắng rồi tiếp tục phân loại theo bảng. Không trả 200 ngay nếu có thể bỏ sót alarm thứ hai.
5. Nếu đã có WO, khóa rồi kiểm tra trạng thái cuối trước khi tra alarm. Cùng ticket đang mở, chỉ khi alarm mới thì ghi thêm, nâng priority nếu nặng hơn (P1 cao nhất), tăng version đúng một dù priority đổi. Giữ nguyên tiêu đề, đối tượng cấp WO, chủ, hạn và trạng thái. Không phát push. Lưu mã, thời điểm nhận, mức độ và đối tượng riêng từng alarm.

| Tình huống N01 | HTTP | Ghi vào Oracle |
|---|---:|---|
| Ticket chưa từng xuất hiện | 201 | Một WO, một S01, một alarm |
| WO mở, alarmId mới | 200 | Thêm một alarm, giữ mức ưu tiên cao nhất, tăng version một, không thêm event WO |
| WO mở, alarmId cũ dù đổi nội dung | 200 | Giữ bản ghi đầu và version |
| WO đã đóng hoặc bị CD từ chối | 200 | Trả nguyên WO, không thêm alarm dù ID alarm mới |

GNOC/T1/A1 MAJOR tạo P2 v1. GNOC/T1/A2 CRITICAL nâng P1 v2. Lặp A2 vẫn v2. A3 WARNING thành v3 P1. GNOC/T2/A1 cùng mã và đối tượng vẫn tạo WO khác. Replay có thể diễn ra khi Redis trống, Oracle vẫn phải bảo đảm duy nhất. Dùng received_at rồi id tăng để sắp alarm. Server yêu cầu đủ trường của [N01](./04-API-CONTRACT.md), không sinh lại ID khi nhận.

## 2. A09 — truy vấn lịch sử FT

1. Chỉ ADMIN và CD. Tìm user có role FT theo ID, không loại FT ngừng hoạt động. Trả 404 nếu sai loại hoặc không có. Trả 400 nếu thiếu hoặc sai định dạng ngày, 422 nếu from > to. Chuyển hai ngày từ Asia/Ho_Chi_Minh sang khoảng UTC nửa mở [đầu from, đầu ngày sau to).
2. Tập gốc là WO_EVENTS có action ASSIGNED hoặc REASSIGNED, ft_user_id bằng FT đích và created_at thuộc khoảng. Nhóm theo ft_user_id, ticket_id, đếm số nhóm cho total. Sắp MAX(created_at) giảm, ticket_id giảm rồi OFFSET và FETCH. Trang ngoài phạm vi trả items rỗng và total thật.
3. Với các ticket trong trang, lấy WO và các sự kiện theo lô trong cùng snapshot đọc. Dựng attempts theo assignment_no tăng chỉ cho lượt nằm trong tập gốc. Không áp bộ lọc ngày hoặc FT lên sự kiện kết quả. Dùng khóa (ticket_id, assignment_no) và action để nối, không dùng version kề nhau.
4. Gán assignedAt từ S02/S09. Với cùng lượt lấy acceptedAt từ S05, completedAt từ S08, rejectedAt và rejectionReason từ S04. Nếu có S08 của lượt n và S09 mở n+1, lấy reworkedAt và reworkReason từ S09 đó dù người mới khác FT. Không suy đoán từ FT hiện tại.
5. Mỗi lượt đủ mốc lấy phần nguyên số giây từ nhận đến nộp, kể cả tạm dừng. Thiếu mốc trả null. Tổng processingSeconds cộng các lượt có số, không có thì null, không dùng thời gian đóng. reworkCount đếm lượt bị CD trả. Lý do từ chối nhận việc lấy S04 gần nhất nếu có.
6. Dòng tổng dùng lần giao đầu, lần nhận đầu có dữ liệu, lần nộp cuối có dữ liệu trong tập, status và closedAt của toàn WO. Không đưa ảnh, URL, token hoặc điện thoại vào kết quả. Trả đúng [HistoryPage](./04-API-CONTRACT.md).

**Dữ liệu đối chứng** — A trả việc lượt 1 trước khi nhận, processingSeconds null. B nhận 09:00, nộp 09:10, CD yêu cầu làm lại 09:20. B nhận 09:25 và nộp 09:32. Một dòng B, hai lượt, 600 + 420 = 1.020 giây, một lần bị trả. Nếu lượt 3 giao C thì B có 600 giây và một lần bị trả, C có 420 giây và 0 lần bị trả. Nếu lượt 3 ngoài khoảng ngày thì vẫn tính kết quả trả của lượt 2 và loại lượt 3.


## 3. L01–L04 và bộ quét lịch

**Mặc định** — Dùng [Spring CronExpression 6 trường](https://docs.spring.io/spring-framework/reference/integration/scheduling.html), múi giờ Asia/Ho_Chi_Minh, Clock tiêm được để test. `0 30 8 * * *` nghĩa là 08:30 mỗi ngày. Lưu mốc UTC. Từ chối chuỗi sai cú pháp hoặc không xác định được lần chạy tiếp theo bằng 422 INVALID_CRON.

- L02 tạo version 1. Nếu bật, nextRunAt là lần chạy đầu tiên sau now. Tắt thì null. L03 khóa theo ID, kiểm phiên bản, áp dụng trường có mặt, xác minh toàn bộ kết quả rồi tăng version một. Chỉ tính lại nextRunAt khi cronExpr thực sự đổi hoặc lịch được bật lại. Các sửa đổi khác giữ nguyên mốc, để mốc đã đến hạn mà chưa quét không bị mất. Không sửa WO đã sinh. L02 cần title, priority, cronExpr, isActive, ftUserId và durationMinutes từ 1 đến 525600. L03 cần expectedVersion và ít nhất một trường sửa. FT phải hoạt động, ngoại lệ duy nhất là PATCH chỉ để tắt lịch.
- L04 theo [file 07](./07-TRANSACTIONS.md), kể cả lịch tắt. Lấy scheduleId, scheduledAt null. Không đổi version lịch và nextRunAt.
- Cả L04 và tick lấy title, priority và FT từ lịch đã khóa. Tạo SCHEDULED với dueAt = createdAt thực tế + durationMinutes. Kiểm tra tài khoản FT lúc sinh. FT hoạt động thì S01 và S02 do SYSTEM, cd_user_id null, v2 lượt 1, ASSIGNED sau commit. Thiếu token vẫn giao. FT mất hiệu lực thì S01 có reason SCHEDULE_FT_INACTIVE, v1 lượt 0, WAITING_CD, FT null, không push. Cả hai nhánh đều lưu hạn.
- `ScheduleScanner` chạy fixed delay 10 giây, lấy tối đa 50 ID đến hạn theo next_run_at rồi id. Không đặt transaction bao cả batch. Mỗi `ScheduleTickService.tick` mở một transaction, khóa lịch và đọc lại. Lịch đã tắt hoặc mốc đã qua xử lý thì bỏ qua.
- Với lịch thực sự đến hạn, lưu scheduledAt bằng mốc cũ, sinh WO theo quy tắc trên, tính mốc mới đầu tiên **sau now**, tăng version lịch và commit cùng WO. Khi máy ngừng qua ba kỳ chỉ bù một WO cho mốc cũ nhất. Gặp lỗi thì rollback riêng lịch đó, ghi log và tiếp tục ID tiếp theo. Không bỏ qua lỗi unique không thuộc UX_WO_DUE_SLOT.
- Nếu hai tiến trình cùng quét một mốc, tiến trình đến sau đọc thấy nextRunAt mới. Index là lớp bảo vệ cuối. Nếu index báo trùng, kiểm tra dòng đã được ghi và nextRunAt trong transaction mới. Báo sai lệch nếu lịch vẫn kẹt, không tự ý xóa WO.
- Một L04 và một lần chạy tự động cùng lúc là hai ý định khác nhau, tạo hai WO. Hai L04 giữ nguyên cùng khóa chỉ tạo một. Khi S01 do thao tác ADMIN kích hoạt L04, lưu actor_type SYSTEM, actor_id null và ghi người gọi ADMIN trong audit log kèm traceId. Không bổ sung enum actor_type mới.

### Ví dụ kiểm thử với đồng hồ cố định

Lịch `0 */5 * * * *` có nextRunAt 01:00Z. Khởi động lại lúc 01:16Z. Chạy hai worker với cùng ID. Cần đúng một WO có scheduledAt 01:00Z, nextRunAt 01:20Z. Bấm L04 lần đầu tạo WO thứ hai có scheduledAt null. Lặp L04 cùng khóa trả WO thứ hai. Không đợi 16 phút trong unit test. Với thời lượng 60 phút và createdAt 01:16Z, hạn của lần chạy bù là 02:16Z, không phải 02:00Z. FT trả việc vẫn giữ hạn này.

## 4. D01 — dashboard API

Dùng một thời điểm now lấy từ Clock và một truy vấn tổng hợp Oracle với COUNT, SUM theo CASE hoặc projection tương đương. Không đọc từng entity. Luôn trả đủ khóa đếm bằng 0 kể cả khi không có WO. So đối chiếu với T02 trên cùng dữ liệu ổn định.

| Đại lượng | Cách tính |
|---|---|
| total | Tất cả WO, kể cả hai trạng thái kết thúc |
| byStatus, byPriority, bySource | Đủ 7, 4, 3 khóa tương ứng. Tổng mỗi nhóm bằng total |
| overdue | due_at khác null và nhỏ hơn now, loại CLOSED và REJECTED_BY_CD. PAUSED vẫn tính |
| cdQueue | WAITING_CD cộng PENDING_APPROVAL |

Không thêm cột tổng lưu sẵn hoặc cache đếm trong demo. D01 và T02 cần cùng điều kiện quá hạn. Với hạn bằng now, overdue=false.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
