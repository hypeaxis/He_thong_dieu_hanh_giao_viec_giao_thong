# 03 · Thiết kế dữ liệu Oracle và kế hoạch migration

Phương án đề xuất cho **7 bảng nghiệp vụ**. Flyway quản lý lịch sử migration riêng. Bản này mô tả ràng buộc để AI Backend viết và thử migration ở bước triển khai. Không phải script DDL đã chạy.

## 1. Quy ước

Mỗi bảng có `id NUMBER(15)` làm khóa chính, sinh từ sequence riêng cho từng bảng. Dùng cùng kiểu cho khóa ngoại. Ký hiệu dưới đây dùng trong toàn bộ tài liệu này.

| Ký hiệu | Kiểu dự kiến | Quy tắc |
|---|---|---|
| ID | NUMBER(15) | Số dương, nhận diện nội bộ |
| V(n) | VARCHAR2(n CHAR) | Cắt khoảng trắng ngoài, chuỗi bắt buộc phải có nội dung |
| T | TIMESTAMP(6) WITH TIME ZONE | Ghi UTC, trả ISO 8601 |
| B | NUMBER(1) | Chỉ 0 hoặc 1, trả boolean qua API |
| N | NUMBER(10) | Số nguyên không âm |
| J | CLOB | JSON hợp lệ, thêm kiểm tra IS JSON |
| ? | Cho phép NULL | Mọi cột khác bắt buộc, kể cả khi có mặc định |

Dùng khóa ngoại thật, không xóa dây chuyền dữ liệu nghiệp vụ. Trạng thái, vai trò, nguồn, mức ưu tiên, chế độ duyệt có CHECK khớp [đặc tả](./01-SCOPE.md) và [ma trận](./05-STATE-MACHINE.md). Với trường tự do dài dùng CLOB, kiểm tra số ký tự tại API trước khi ghi.

## 2. Từ điển trường

### APP_USERS

- `username V(64)` duy nhất, lưu chữ thường. `password_hash V(255)` chỉ giữ chuỗi băm mật khẩu. `full_name V(160)`, `phone V(32)?`, `role V(10)` thuộc ADMIN/CD/FT, `is_active B` mặc định 1.
- Chỉ lưu mật khẩu đã băm, không trả mật khẩu hay hash trong JSON. A04 không được tạo ADMIN.

### USER_DEVICES

- `user_id ID` → APP_USERS, `device_id V(128)` duy nhất theo bản cài, `device_name V(160)`, `platform V(16)`, `push_token V(1000)?` duy nhất khi có giá trị, `is_active B` mặc định 1, `last_seen_at T`.
- `binding_id V(64)` đổi mỗi lần đăng ký thành công. Logout chỉ thu hồi khi khớp chủ, device_id và binding_id. Khi đổi tài khoản, cập nhật cùng dòng trong giao dịch. Nếu token đang thuộc dòng khác, thu hồi ở dòng cũ trước.
- `registration_seq NUMBER(15) DEFAULT 0 NOT NULL` với CHECK từ 0 tới 999999999999999. Mốc 0 chỉ dùng cho dòng từ bản cũ chưa có số. Khi đăng ký mới chỉ lưu 1 trở lên. Đọc và cập nhật dưới khóa của device_id, không đặt UNIQUE cho sequence này. A02, A07 và thao tác gỡ token không đặt lại mốc.
- Gỡ máy hoặc logout đặt token NULL và tắt hoạt động. Máy chưa cấp quyền vẫn hoạt động nhưng token NULL, không đủ điều kiện nhận push. Index `(user_id,is_active)`.

### SCHEDULES

- `title V(200)`, `cron_expr V(120)`, `priority V(2)`, `is_active B`, `next_run_at T?`, `version N` bắt đầu 1. Bật lịch phải có lần chạy tiếp theo. Lịch tắt có next_run_at NULL. Index `(is_active,next_run_at)`.
- `ft_user_id ID` → APP_USERS, `duration_minutes N` CHECK từ 1 đến 525600, cả hai NOT NULL. Khi ghi lịch kiểm tra vai trò FT và hiệu lực, trừ lệnh chỉ tắt lịch. Không lưu ftName, đọc theo FK.
- Quy tắc múi giờ và chạy bù tại [kiến trúc](./09-ALARMS-SCHEDULES.md). Khóa dòng khi chạy, sửa hoặc tắt.

### WORK_ORDERS

| Nhóm | Các trường ngoài id | Ràng buộc |
|---|---|---|
| Nhận diện | `wo_code V(32)`, `source V(12)`, `version N`, `assignment_no N` | Mã duy nhất, ví dụ WO-000101. Khởi tạo theo S01. |
| Nguồn ngoài | `source_system V(40)?`, `external_ticket_id V(128)?`, `upstream_status V(10)?` | Chỉ ALARM bắt buộc cặp định danh, nguồn khác phải để cả hai NULL. Cột trạng thái dự phòng để NULL, không xuất API. |
| Lịch | `schedule_id ID?` → SCHEDULES, `scheduled_at T?` | SCHEDULED phải có schedule_id. Chạy định kỳ có scheduled_at đúng mốc lịch. Chạy ngay để scheduled_at NULL. Hai nguồn còn lại để cả hai NULL. |
| Chống tạo lặp | `creation_key V(100)?`, `creation_hash V(64)?` | Bắt buộc theo cặp cho tạo tay và chạy ngay. Khóa cấp toàn hệ thống, có tiền tố loại lệnh và ID người gọi trước UUID. |
| Hiển thị | `title V(200)`, `description CLOB?`, `target_object V(160)?`, `priority V(2)` | Mô tả tối đa 2.000 ký tự. Đối tượng bắt buộc cho ALARM. |
| Người xử lý | `cd_user_id ID?`, `ft_user_id ID?` | Cả hai → APP_USERS. CD có thể NULL khi SYSTEM giao. FT NULL khi WAITING_CD hoặc REJECTED_BY_CD. Các trạng thái khác có FT. |
| Vòng đời | `status V(24)`, `approval_mode V(8)`, `due_at T?`, `created_at T`, `closed_at T?` | approval_mode mặc định và chỉ nhận CD. due_at bắt buộc trừ ALARM có assignment_no=0. closed_at chỉ có và bắt buộc ở hai trạng thái cuối. |
| Dự phòng | `approver_type V(10)?`, `ai_confidence NUMBER(5,4)?`, `ai_note CLOB?` | Demo để NULL. Lấy người duyệt từ WO_EVENTS. |

**Khóa duy nhất suốt vòng đời.** Dùng UNIQUE `(source_system,external_ticket_id)` và CHECK yêu cầu cả hai cùng có hoặc cùng vắng tùy nguồn. Tuyệt đối không lọc theo status. Oracle cho phép nhiều dòng có toàn bộ thành phần khóa NULL. Đối chiếu [quy tắc khóa Oracle](https://docs.oracle.com/en/database/oracle/oracle-database/19/sqlrf/constraint.html).

**Khóa lượt lịch.** Dùng unique index có điều kiện, cả hai biểu thức chỉ trả schedule_id và scheduled_at khi scheduled_at khác NULL, các trường hợp còn lại trả NULL cho cả hai. Nhờ đó có thể Chạy ngay nhiều lần trên cùng một lịch với các creation_key khác nhau. Thêm UNIQUE riêng trên creation_key.

**Truy vấn.** Index `(ft_user_id,status,priority,due_at)` và `(status,created_at)`. Khi xung đột unique, đọc lại theo đúng khóa nghiệp vụ sau rollback. Không nuốt lỗi unique của cột khác.

### ALARMS

- `ticket_id ID` → WORK_ORDERS, `source_system V(40)`, `external_alarm_id V(128)`, `alarm_code V(80)`, `target_object V(160)`, `severity V(16)`, `raw_payload J`, `alarm_status V(10)`, `received_at T`, `cleared_at T?`.
- UNIQUE `(ticket_id,external_alarm_id)`, index `(ticket_id,received_at,id)`. Đồng nhất source_system với WO. Demo ghi ACTIVE và cleared_at NULL, không dùng để xét duyệt. Lưu payload đầu sau khi bỏ dữ liệu xác thực.

### WO_EVIDENCES

- `ticket_id ID` → WORK_ORDERS, `assignment_no N`, `submitted_by ID` → APP_USERS, `description CLOB?`, `image_keys J` mặc định mảng rỗng, `submitted_at T`.
- UNIQUE `(ticket_id,assignment_no)`. Mỗi lượt tối đa một lần hoàn thành. Dịch vụ kiểm tra mô tả đã trim hoặc mảng có ảnh thật. Ghi khóa ảnh cuối cùng, không ghi URL ký tạm.

### WO_EVENTS

- `ticket_id ID` → WORK_ORDERS, `actor_id ID?` → APP_USERS, `actor_type V(12)` thuộc CD, FT, SYSTEM, SOURCE. Chỉ người dùng phải có actor_id. `action V(32)` theo ma trận, `from_status V(24)?` chỉ NULL khi tạo, `to_status V(24)`.
- `reason V(500)?`, `created_at T`, `assignment_no N`, `ft_user_id ID?` → APP_USERS ghi FT gắn với bước đó, `wo_version N`. UNIQUE `(ticket_id,wo_version)`. Luôn sắp theo wo_version tăng. Khi FT từ chối vẫn ghi được ai vừa trả việc.
- Chỉ thêm bản ghi. Không sửa lý do cũ khi CD giao lại. Không dùng việc thiếu số phiên bản làm bằng chứng mất sự kiện vì cảnh báo cũng có thể làm tăng version.
- A09 dùng index `(ft_user_id,action,created_at,ticket_id)` và `(ticket_id,assignment_no,action)`. S02 và S09 lưu FT đích, S04 và S08 lưu FT thao tác. S09 có số lượt mới, lý do thuộc bằng chứng lượt ngay trước. Không ghi đè bảng bằng chứng.

## 3. Migration và dữ liệu khởi đầu

| Thứ tự | Kết quả cần tạo | Kiểm tra |
|---|---|---|
| V1 | APP_USERS, USER_DEVICES, SCHEDULES | Trùng tên, trùng máy, sai vai trò đều bị từ chối |
| V2 | WORK_ORDERS và ALARMS | Thử hai WO tay, hai nguồn cùng ID, gửi lặp sau đóng, hai lượt Chạy ngay khác khóa |
| V3 | WO_EVIDENCES, WO_EVENTS và chỉ mục còn lại | Một lượt nộp hai lần bị chặn, lịch sử nhiều lượt giữ đủ |
| Seed chỉ cho demo | 4 người và một lịch tắt | Khởi động lần hai không nhân bản dữ liệu, không đổi mật khẩu hiện có |

Tài khoản mẫu là `admin.demo` (ADMIN), `cd.demo` (CD), `ft.a` và `ft.b` (FT). Nạp bí mật riêng từ môi trường demo. Lịch mẫu “Kiểm tra nguồn BTS” giao ft.a, thời lượng 60 phút, dùng P3 và `0 */5 * * * *`, tắt cho đến khi chạy ca lịch. Không gắn cứng ID trong test hay service. ID 10, 20, 31, 32 trong ví dụ API là giả định.

## 4. Điều kiện bàn giao

Chạy trên schema Oracle trống dành riêng cho kiểm thử rồi chạy lại trên chính schema đó. Kiểm tra Flyway không áp lại migration, không dùng tự tạo schema từ ORM để thay thế. Thử rollback khi chèn WO_EVENTS lỗi, gửi đồng thời hai bản tin đầu tiên, đọc lại alarm, hạn và lịch sử FT sau restart. Không sửa migration đã áp dụng trên môi trường dùng chung. Nếu phát hiện schema cũ, đối chiếu và lập migration tăng dần trước khi thay đổi.

## 5. Quyết định ánh xạ để viết migration

| Bảng | Entity | Sequence, tăng 1 | Unique có tên để nhận diện khi lỗi |
|---|---|---|---|
| APP_USERS | AppUser | SEQ_APP_USERS | UK_USR_NAME |
| USER_DEVICES | UserDevice | SEQ_USER_DEVICES | UK_DEV_INSTALL, UK_DEV_TOKEN |
| SCHEDULES | WorkSchedule | SEQ_SCHEDULES | Khóa chính id |
| WORK_ORDERS | WorkOrder | SEQ_WORK_ORDERS | UK_WO_CODE, UK_WO_SOURCE, UK_WO_CREATE, UX_WO_DUE_SLOT |
| ALARMS | Alarm | SEQ_ALARMS | UK_ALARM_EXT |
| WO_EVIDENCES | WoEvidence | SEQ_WO_EVIDENCES | UK_EV_TURN |
| WO_EVENTS | WoEvent | SEQ_WO_EVENTS | UK_EVT_VER |

- Tên sequence và constraint là chuẩn đề xuất cho schema mới. Dùng allocationSize 1. Với WO lấy NEXTVAL đúng một lần trước khi tạo mã, định dạng `WO-` cộng ID đệm tối thiểu 6 chữ số, không cắt phần vượt 6 số. Không dùng MAX(id)+1. Không giả định ID liên tiếp sau rollback.
- ID dùng Long, trường version, registrationSeq và assignmentNo dùng long, T dùng OffsetDateTime UTC, enum dùng tên chuỗi, B dùng bộ chuyển 0/1. JSON lưu dưới dạng CLOB và kiểm tra JSON ở Oracle. Không gắn kiểu CLOB vào điều kiện DISTINCT, GROUP BY hay sort. Mỗi bảng ánh xạ khóa ngoại bằng ID, truy vấn chi tiết theo lô, tránh cascade xóa.
- `WORK_ORDERS.version` tăng theo logic nghiệp vụ S01–S10 và alarm. Dùng khóa bi quan và gán thủ công. Không dùng thêm JPA @Version cho trường này, vì một transaction có thể sinh hai sự kiện trước khi flush. `SCHEDULES.version` cũng tăng thủ công dưới khóa.
- Đặt `UK_WO_SOURCE` đúng thứ tự source_system, external_ticket_id. Dùng CHECK với IS NULL và IS NOT NULL tường minh để chặn khóa nửa rỗng. `UX_WO_DUE_SLOT` có hai biểu thức logic `CASE WHEN scheduled_at IS NOT NULL THEN schedule_id END` và `CASE WHEN scheduled_at IS NOT NULL THEN SYS_EXTRACT_UTC(scheduled_at) END`. Đối chiếu kiểu và khả năng lập index khi chạy migration trên Oracle mục tiêu.
- Ràng buộc CHECK riêng cho lịch, thứ tự ưu tiên, kiểu actor, action, trạng thái, số lượt và trạng thái đóng. Kiểm tra quan hệ nhiều bảng trong giao dịch dịch vụ. Dùng `@Lob` và xác minh schema thực trên Oracle cho từng trường CLOB.
- `V1__identities_schedules.sql` → `V2__orders_alarms.sql` → `V3__evidence_events.sql` trong `src/main/resources/db/migration/`. Mỗi migration tạo cả sequence và ràng buộc của bảng mình sở hữu. Seed là bước riêng chỉ trên profile demo hoặc it với tài khoản từ môi trường.

**Nếu đã chạy migration cũ** — Giữ checksum và tạo V4 hoặc số trống kế tiếp. Rà dữ liệu cũ, thêm cột nullable trước, lập danh sách lịch thiếu FT hoặc thời lượng, WO thiếu hạn và dữ liệu duyệt hoặc trạng thái nguồn cũ. Chỉ backfill theo ánh xạ Nam xác nhận, bảo toàn lịch sử cũ, không tự chọn FT hoặc xóa dữ liệu. Kiểm tra trước khi siết CHECK và NOT NULL. Nếu còn dòng chưa ánh xạ, báo riêng và kiểm thử schema mới trên môi trường độc lập. Với repo trống, đưa ngay định nghĩa v1.1.1 vào V1–V3.

**Nâng từ schema đã có USER_DEVICES** — Nếu chưa có registration_seq, migration tăng dần thêm cột và CHECK như trên, mốc ban đầu 0 cho các dòng cũ. Giữ nguyên chủ, binding_id và token. Dùng lại khối migration nâng cấp nếu đang thêm nhiều thay đổi cùng đợt. Thử từ schema trống và bản sao schema cũ, kiểm tra A05 đầu tiên thành công, đăng ký số cũ bị chặn kể cả sau restart. Không sửa checksum migration đã chạy.

## 6. Truy vấn đối soát chỉ đọc

Thay biến bind bằng ID do bài thử vừa tạo. Hai truy vấn đầu phải trả rỗng. Truy vấn cuối phải khớp chuỗi action của ca đang kiểm tra.

```sql
SELECT source_system, external_ticket_id, COUNT(*) AS copies
FROM work_orders WHERE source = 'ALARM'
GROUP BY source_system, external_ticket_id HAVING COUNT(*) > 1
```

```sql
SELECT ticket_id, assignment_no, COUNT(*) AS copies
FROM wo_evidences
GROUP BY ticket_id, assignment_no HAVING COUNT(*) > 1
```

```sql
SELECT wo_version, action, from_status, to_status, assignment_no, actor_type, actor_id
FROM wo_events WHERE ticket_id = :ticket_id ORDER BY wo_version
```

Không đếm bảng hệ thống hoặc Flyway là bảng nghiệp vụ. Không chạy clean, repair, drop hoặc sửa checksum để che sai lệch migration.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
