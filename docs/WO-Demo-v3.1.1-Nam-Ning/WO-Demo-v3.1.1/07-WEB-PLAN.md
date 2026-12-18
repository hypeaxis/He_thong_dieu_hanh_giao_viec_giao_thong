# 07 · Ning · Kế hoạch React web quản trị

Dùng Next.js, React, TypeScript. Giữ router của repo hiện có. Với dự án mới đề xuất App Router, mỗi route có page mỏng, phần tương tác đặt trong component client. Chỉ sửa web và test của web. Đọc [quy ước TypeScript](./02-ARCHITECTURE.md), [04](./04-API-CONTRACT.md) và [05](./05-STATE-MACHINE.md).

## 1. Chín màn hình cần bàn giao

| Màn hình | Route đề xuất | Người dùng | Thành phần chính | Thao tác |
|---|---|---|---|---|
| Đăng nhập | `/login` | ADMIN, CD | LoginForm, SessionGate | A01, A02 |
| Dashboard | `/dashboard` | ADMIN, CD | SummaryCards, QueueLinks | D01 → T02 |
| Danh sách WO | `/tickets` | ADMIN, CD | TicketFilters, TicketTable | T02, A03 |
| Chi tiết WO | `/tickets/[id]` | ADMIN xem, CD xử lý | TicketHeader, EvidenceList, AlarmList, Timeline, ActionDialog | T03, A03, T04, T05, T11 |
| Tạo WO tay | `/tickets/new` | CD | ManualForm, ActiveFtPicker | A03, T01 |
| Việc định kỳ | `/schedules` | ADMIN | ScheduleList, ScheduleEditor | A03, L01–L04 |
| Nhân viên và thiết bị | `/users` | ADMIN | UserTable, UserForm, DevicePanel | A03, A04, A06–A08 |
| Lịch sử FT | `/users/[id]/history` | ADMIN, CD | FtHistoryFilter, HistoryTable, Attempts | A03, A09, mở T03 |
| Mô phỏng nguồn | `/upstream` | ADMIN, CD trong demo | AlarmSimulator, ResultPanel | N01, mở T03 |

**Bố cục đề xuất** — Thanh điều hướng theo quyền, tiêu đề trang và hành động chính ở trên, bộ lọc và bảng ở dưới. Chi tiết đặt thông tin và bằng chứng bên trái, hành động và lịch sử bên phải. Khi hẹp, xếp một cột, hành động không che nội dung. Nhãn trạng thái có chữ, không chỉ dựa vào màu. Mọi trang có đang tải, trống, lỗi kèm thử lại, dữ liệu cũ đang làm mới và trạng thái mất quyền. Dùng định dạng giờ Việt Nam, hiển thị “Chưa có hạn” khi null.

## 2. Trình tự thực hiện

### W01 · Phiên và khung điều hướng

**Đầu vào** TS1–TS3, B03 khi ghép thật. Tạo `src/features/session`, `src/lib/client`, shell, route guard và trang login. Phiên demo đề xuất giữ JWT trong bộ nhớ từng tab, reload thì đăng nhập lại. Không dùng cache SSR dùng chung cho dữ liệu cá nhân. Không đưa JWT vào query. Nếu đã có cơ chế phiên phù hợp, giữ cơ chế đó.

1. Gọi A01. Nhận FT thì bỏ phiên web, hướng dẫn vào app. ADMIN vào dashboard, CD vào danh sách với bộ lọc WAITING_CD. Cho mọi vai trò hợp lệ đi tới dashboard.
2. Guard khi mở URL trực tiếp và khi dựng menu. Riêng CD vào lịch sử qua bộ chọn FT trên menu, không buộc đi qua trang ADMIN. Nếu dùng route lồng, không đặt guard chỉ ADMIN trên layout cha của lịch sử.
3. A02 gửi `{}`, xử lý 204 rồi xóa dữ liệu và dừng polling. Với mất kết nối vẫn xóa phiên cục bộ. Xử lý 401 một lần, không lặp điều hướng.

**Đạt** E02–E03. Đăng nhập ở hai cửa sổ độc lập, không thấy dữ liệu chéo.

### W02 · Danh sách và tạo tay

**Đầu vào** W01, A03 và B04. Tạo `features/tickets` và ActiveFtPicker dùng lại. Tải mọi trang FT hoạt động khi chọn, tránh chỉ lấy 20 người đầu. Luôn dùng ID người, không gửi tên.

- Đồng bộ URL với status, source, priority, ftUserId, woCode, overdue=true, sort, page và size. Lọc mới về page 0. Dùng sort theo file 04. Không sắp cục bộ một trang rồi coi là toàn bộ. Hàng hiển thị mã, tiêu đề, nguồn, ưu tiên, FT, trạng thái và hạn. Mở bằng ticketId. Phân biệt lịch tự sinh và Chạy ngay bằng scheduledAt.
- Tạo tay yêu cầu title 1–200, priority, dueAt tương lai. description tối đa 2.000, targetObject tối đa 160 và FT tùy chọn. Chuyển giờ nhập ở Việt Nam thành ISO có offset hoặc UTC. Không lấy múi giờ máy làm mặc định khi ở vùng khác.
- T01 khóa nút và giữ UUID theo ý định. Thành công mở T03. Có FT thì chờ nhận, không có FT thì chờ CD. Không gọi T04 sau khi server đã giao.

**Đạt** E05–E06. Chạy cả hai nhánh, thử mất phản hồi, nhấn đúp và trả lại bộ lọc khi bấm Back.

### W03 · Chi tiết, giao và duyệt

**Đầu vào** W02, B04 rồi B05. Đọc T03 theo ticketId, không thêm page, size hoặc sort. Đọc trực tiếp WoDetailDto, không dùng items. Hiện mã WO, mã ngoài nếu có, thông tin, FT, lượt, hạn và version. Dùng ba khối riêng. Alarm tăng theo receivedAt như phản hồi, lịch sử tăng theo woVersion, bằng chứng mới nhất trước. Mỗi bằng chứng hiển thị người nộp, thời điểm, mô tả, ảnh, reworkReason và reworkedAt của chính lượt đó. Không dùng lastReworkReason thay cho lịch sử. Nếu tên trống dùng ID hoặc nhãn tác nhân hệ thống.

| Trạng thái | Lệnh duy nhất khi xác nhận | Đầu vào, kết quả |
|---|---|---|
| WAITING_CD | T04 Tiếp nhận và giao | Chọn FT. dueAt null thì bắt nhập tương lai. Đã có hạn thì hiển thị chỉ đọc và loại hẳn trường khỏi JSON. Nhận WAITING_FT |
| WAITING_CD | T05 Từ chối | reason sau trim 1–500, kết quả REJECTED_BY_CD |
| PENDING_APPROVAL | T11 Duyệt đóng | decision=ok, chỉ kèm expectedVersion, kết quả CLOSED |
| PENDING_APPROVAL | T11 Không duyệt | decision=not_ok, reason 1–500 và ftUserId hoạt động. Chọn sẵn người cũ nếu hợp lệ. Nhận WAITING_FT, không gọi T04 |
| Trạng thái khác hoặc ADMIN | Đọc | Không hiện lệnh ghi |

**Polling** — Danh sách và chi tiết đang mở hỏi lại mỗi 5 giây. Không chồng request. Dừng khi chuyển trang, ẩn tab hoặc hết phiên. Khi trở lại, tải một lần. Tách snapshot đang xem với bản nháp modal. Nếu version đổi, giữ nguyên nội dung, báo dữ liệu mới và yêu cầu đọc lại trước khi chấp nhận lệnh. Khi 409, không tự gửi lại. Refresh ảnh hết hạn bằng T03 một lần, tránh vòng lặp. Nếu getUrl null thì vẫn hiển thị mô tả và nút thử lại.

**Đạt** E07–E09, E15–E16 và E25. Trình diễn giao lại cùng và khác FT, thử hai CD thao tác đồng thời.

### W04 · Mô phỏng cảnh báo

**Đầu vào** B06 hoặc mẫu F-WO. Cho nhập sourceSystem, alarmCode, targetObject, severity. Sinh title từ mã và đối tượng, cho sửa, giới hạn 200. Hiện hai ID ở mục nâng cao. Khởi tạo UUID riêng cho externalTicketId và externalAlarmId, giữ dạng chuỗi. Hiển thị người dùng biết đang gửi mới hay thử lại.

| Ý định | externalTicketId | externalAlarmId | Kết quả |
|---|---|---|---|
| Sự cố mới | Mới | Mới | 201, WO mới |
| Thử lại | Giữ | Giữ | 200 nếu đã ghi, 201 nếu chưa ghi |
| Thêm cảnh báo cùng ticket | Giữ | Mới | WO mở thì tăng version, chỉ nâng ưu tiên nếu nặng hơn |
| Gửi lại sau khi kết thúc | Giữ | Cũ hoặc mới | 200 WO cũ, không đổi |

Sau N01 mở được T03, hiện mã nội bộ và hai ID nguồn. Không suy ra đã thêm alarm chỉ từ HTTP 200. Không tạo bảng nguồn, lệnh báo hết hoặc trường approvalMode.

**Đạt** E17–E18. Hai ticket khác ID cùng trạm có hai mã WO.

### W05 · Lịch

**Đầu vào** A03, B07. L01 có phân trang. L02 có đúng sáu trường title, priority, cronExpr, ftUserId, durationMinutes nguyên 1–525600, isActive. Hiện múi giờ Việt Nam, ví dụ `0 30 8 * * *` là 08:30 hằng ngày. Hiện FT, số phút và nextRunAt, lịch tắt hiển thị “Đã tắt”.

1. L03 gửi expectedVersion của lịch và trường thay đổi, không gửi null. Khi FT bị khóa vẫn cho chỉ tắt lịch. Nếu scanner vừa tăng version thì tải lại danh sách và giữ nháp cho xem.
2. L04 gửi `{}` và Idempotency-Key kể cả lịch tắt. Đọc WO trả về rồi mở chi tiết. Trường hợp WAITING_CD đọc lý do từ CREATED trong T03, không tự giao. Người dùng ADMIN không có quyền giao.
3. Xem WO sinh thật qua T02 nguồn SCHEDULED rồi T03. Không giả lập bằng timer trên trình duyệt.

**Đạt** E19–E21. Hạn tính từ giờ tạo, Chạy ngay không di chuyển mốc tự chạy.

### W06 · Dashboard, người dùng và máy

**Đầu vào** B03, B07. D01 hiển thị tổng, đủ 7 trạng thái, 4 ưu tiên, 3 nguồn, quá hạn và hai hàng chờ riêng. Card tổng CD dùng cdQueue. Khi bấm dùng T02 với status=WAITING_CD,PENDING_APPROVAL. Các card khác truyền đúng tham số status, priority, source hoặc overdue=true, tổng bỏ lọc. Không gửi cdQueue làm query. Tải lại sau ghi hoặc khi quay về.

ADMIN dùng A03/A04 tạo CD hoặc FT theo giới hạn file 04. Không có thao tác sửa quyền, khóa tài khoản hay xóa người. A06 dùng User.id ở path, hiển thị tên, platform, isActive, hasPushToken và lastSeenAt. Gọi A07 sau xác nhận và A08 với ID số của dòng máy. 202 RECORDED ghi “Đã ghi mô phỏng”, QUEUED ghi “Đã xếp hàng”, không hiển thị “Đã nhận”. Từ dòng FT mở W07. Ví dụ user 31 có dòng máy 51 thì gọi A06 cho 31, A07/A08 cho 51. FT vừa tạo sẽ chưa có máy tới khi app đăng nhập và gọi A05. Không hiện lệnh gửi thử khi không có dòng thiết bị. Web không gọi A05 và không tự cấp registrationSeq.

**Đạt** E04, E22, E27. Không lộ token hoặc bindingId trong bảng.

### W07 · Lịch sử làm việc FT

**Đầu vào** B06, F-HISTORY. ADMIN và CD mở bằng ID người. Bộ chọn A03 của CD chỉ liệt kê FT hoạt động. Cho phép mở ID FT cũ qua URL đã biết. Hành động giao luôn dùng danh sách FT hoạt động riêng.

1. Đề xuất mặc định từ đầu tháng đến hôm nay giờ Việt Nam. Giữ YYYY-MM-DD, không chuyển thành ngày UTC. Chọn FT hoặc đổi ngày đưa về trang 0. Thiếu ngày hoặc from sau to thì báo cạnh ô.
2. Gọi A09, một dòng mỗi WO với mã, tiêu đề, assignedAt, acceptedAt, completedAt, closedAt, processingSeconds định dạng giờ phút giây, reworkCount, status và rejectionReason. null hiển thị dấu gạch, 0 vẫn là 0. Bấm mã mở T03, Back giữ bộ lọc.
3. Mở rộng attempts theo số lượt tăng, hiển thị ngày giờ, lý do trả việc của FT và lý do không duyệt của CD riêng. Không tính lại theo mốc đầu và cuối, không lấy T02 để dựng báo cáo. Ghi chú “Lọc theo ngày giao, tính cả tạm dừng, không tính chờ duyệt”.
4. Kiểm tra FT từng từ chối, nộp hai lần và đổi người. Dữ liệu mẫu B cho 00:17:00 và một lần bị trả. Bàn giao ảnh chụp đã che thông tin cùng test E23–E24.

## 3. Bàn giao Web

Chạy lint, typecheck, test component với transport giả, build và test trình duyệt trên BE thật theo [10](./10-ENVIRONMENT.md). Tối thiểu có test modal qua hai chu kỳ polling, retry cùng khóa, dashboard mở đúng bộ lọc, giữ phiên theo vai trò và A09 nhiều lượt. Báo riêng từng màn, mã E, revision và lỗi chờ BE.

---

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
