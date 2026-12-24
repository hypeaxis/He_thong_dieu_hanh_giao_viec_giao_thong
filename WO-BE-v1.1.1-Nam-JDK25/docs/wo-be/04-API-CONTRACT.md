# WO Demo · API Contract v1.1.1

**Nam và Ning · Bản đề xuất để duyệt trước khi code · 18/12/2026**

Tài liệu này dùng độc lập cho Backend, Web và ứng dụng nhân viên. Phiên bản hợp đồng dự kiến `1.1.1`, gồm **26 thao tác HTTP**. Chưa phải API đã triển khai. Mọi ID, token, tên máy, URL và thời gian trong ví dụ là dữ liệu minh họa. Mỗi ví dụ đứng độc lập, trừ hai chuỗi kiểm tra ở cuối.

**Đọc trước khi ghép với BE v1.1.1 và kế hoạch v3.1.1** — Bản này thay bản đã gửi trước. Cùng 26 đường gọi, nhưng mẫu A05 cũ thiếu `registrationSeq` sẽ bị từ chối. Nâng cấp app, mock, Postman và BE cùng đợt. Đề nghị hai bên xác nhận lại C07–C09 trước khi chốt B01. Đây là số bản tài liệu của demo, không bảo đảm tương thích ngược.

## Các điểm cần thống nhất

Đề nghị phản hồi theo mã C01–C09. Nếu cần sửa, ghi mã, hành vi muốn đổi và một ví dụ đầu vào, đầu ra. Ví dụ “Đồng ý các mục còn lại. C03 tính từ giờ lịch gốc khi chạy bù.”

| Mã | Đề xuất làm chuẩn cho bản demo | Tình huống cần kiểm tra |
|---|---|---|
| C01 | Một cặp hệ thống nguồn và ID ticket chỉ có một WO, suốt vòng đời. Khác ID tạo WO riêng. | Xác nhận nguồn có ID ticket độc lập. Nếu chỉ có sự kiện alarm thô, cần chốt cách xác định ticket trước khi nối nguồn thật. |
| C02 | CD duyệt mọi WO. Hoãn tự duyệt, báo hết cảnh báo và đồng bộ trạng thái ngược. | Nộp hợp lệ luôn về PENDING_APPROVAL. Không có nút gọi clear hoặc đọc bảng nguồn trong bản demo này. |
| C03 | Tạo tay có hạn. Giao cảnh báo lần đầu phải thêm hạn. Lịch lấy thời điểm sinh thực tế cộng số phút. | Chạy bù lúc 09:30 với 60 phút thì hạn 10:30, dù mốc lịch là 08:00. Giao lại không đặt lại hạn. |
| C04 | Lịch và Chạy ngay giao thẳng FT đã cấu hình. Nếu tài khoản FT bị khóa sau khi lưu lịch, chuyển hàng chờ CD. | FT chỉ thiếu token vẫn được giao. Phân biệt tình trạng tài khoản với thiết bị. |
| C05 | Lịch sử FT nhóm một dòng mỗi WO, lọc theo ngày giao. Cộng thời gian từng lượt đã nộp, tính cả pause, loại thời gian chờ CD. | B nộp rồi bị trả cho C thì B chịu lần không duyệt, C không chịu. |
| C06 | CD và ADMIN xem mọi lượt. FT đang được giao chỉ xem bằng chứng của chính mình và lý do làm lại cần thiết. | C nhận việc từ B không được cấp URL ảnh của B. |
| C07 | expectedVersion cho WO và lịch, Idempotency-Key cho T01/L04. A05 cần registrationSeq, A02 trên app dùng bindingId. | A05 số 11 tới sau số 12 phải trả 409, còn logout cũ trả 204 và không gỡ máy mới. |
| C08 | uploads[].putUrl và URL GET tối đa 600 giây. Mỗi ảnh tối đa 5 MiB và 20.000.000 pixel. | Ảnh 24 triệu pixel dù đủ nhỏ theo byte vẫn cần thu nhỏ. Thử alarm xen sau PUT. |
| C09 | Gửi FCM theo token native. Nhật ký có cấu trúc cho demo, hoãn bảng lưu kết quả gửi riêng. | MOCK chỉ xác nhận chọn đích. Để chứng minh nhận thật cần kiểm tra FCM trên hai máy. |

**Mẫu phản hồi để gửi lại Nam**

```text
Đã đọc API Contract WO v1.1.1 ngày 18/12/2026
Các mục đồng ý =
Các mục cần sửa (mã C, API, ví dụ request và kết quả mong muốn) =
Điểm còn thiếu dữ liệu để kết luận =
Người phản hồi và ngày =
```

**Phạm vi demo** — A09 cung cấp lịch sử FT. CD duyệt mọi WO. Không gọi clear hoặc tra trạng thái nguồn. Không gửi approvalMode hoặc phụ thuộc upstreamStatus.

**Kết nối** — Thống nhất base URL khi ghép. Ví dụ `http://192.168.1.20:8080` trong mạng thử. Không gắn cứng IP. Chỉ dùng dữ liệu demo trong môi trường LAN thử nghiệm. Swagger dự kiến ở `/swagger-ui/index.html` và OpenAPI ở `/v3/api-docs` khi có bản chạy.

**Khi ghép trên máy khác** — Hai bên điền base URL của API, địa chỉ web gồm giao thức và cổng (Origin), cùng địa chỉ MinIO dùng để ký URL. Kiểm tra đăng nhập và PUT ảnh bằng đúng địa chỉ sẽ dùng trong buổi demo.

**Từ viết tắt** — WO là phiếu công việc, CD là điều phối viên, FT là nhân viên hiện trường, ADMIN là quản trị viên. `ticketId` là số nội bộ để gọi API. `woCode` là mã hiển thị. `externalTicketId` và `externalAlarmId` là chuỗi bên nguồn. Không đổi các ID chuỗi sang số.

## 1. Quy ước chung

- Dùng JSON UTF-8, thời gian UTC ISO 8601. Trừ đăng nhập, mọi API dùng `Authorization: Bearer <JWT>`. Server suy ra người thao tác và quyền từ phiên. Không tin `userId` do FT tự truyền. Ngoại lệ riêng cho URL MinIO đã ký, không đính kèm JWT.
- Dấu `?` sau tên trường trong mô tả kiểu dữ liệu biểu thị trường tùy chọn. Dấu `?` ở đầu chuỗi query chỉ là dấu phân cách URL. Giá trị tùy chọn vắng mặt mang nghĩa mặc định mô tả ở từng lệnh. Kết quả liệt kê luôn có `items` là mảng, `page` bắt đầu 0, `size` mặc định 20, tối đa 100, `total` là tổng trước phân trang. Trường đơn không có dữ liệu trả null. Mảng chưa có phần tử trả [].
- Lệnh tạo tay và Chạy ngay bắt buộc header `Idempotency-Key` là UUID mới cho một ý định. Lưu cùng hash của payload chuẩn hóa gồm ID tài nguyên và nội dung. Thử lại cùng lệnh dùng lại khóa. Trả 200 với WO hiện tại nếu trùng, 409 nếu đổi nội dung. Không dùng lại khóa cho lần bấm mới.
- T04–T11 đều yêu cầu `expectedVersion` của WO, kể cả khi xin link ảnh. L03 dùng version của lịch. N01 dùng danh tính nguồn và alarm, không gửi expectedVersion. Khi mất phản hồi lệnh cập nhật, đọc lại dữ liệu trước khi bấm tiếp. Không tự gắn phiên bản mới để lặp lệnh cũ.
- Nếu không ghi khác, GET trả 200, POST thao tác trả 200. `WO` là phản hồi gọn ở mục 2. `Page<X>` bọc mảng đối tượng X như ví dụ. Khi nhận trường lạ, kiểu sai hoặc JSON hỏng trả 400.
- Path `{id}` là số nguyên dương. Các giá trị thời gian trả UTC có hậu tố Z. Hạn nhận ISO 8601 có offset. Chuyển sang giờ Việt Nam khi hiển thị. Các enum nguồn gồm ALARM, MANUAL, SCHEDULED. Ưu tiên gồm P1, P2, P3, P4, theo thứ tự từ cao xuống thấp.
- Khi polling, lấy dữ liệu mỗi 5 giây ở trang đang mở, giữ nội dung và version lúc mở form. Phản hồi mới hơn không tự thay version trong lệnh người dùng đang soạn. 409 thì tải lại và đề nghị xác nhận lại.

### Kiểu định danh và số đếm

| Dùng ở đâu | Kiểu và quy tắc |
|---|---|
| REST id của User, Device, Schedule và Event, ticketId, ftUserId, cdUserId, actorId, userId, scheduleId, submittedBy | Số nguyên dương khi có giá trị, tối đa 15 chữ số. Giữ null khi chưa có dữ liệu. Path {id} dùng biểu diễn thập phân |
| externalTicketId, externalAlarmId, sourceSystem, woCode | Chuỗi, giữ số 0 đầu. Ví dụ `"00042"` và `"AL-001"` |
| deviceId, bindingId, traceId, objectKey và Idempotency-Key | Chuỗi. deviceId nhận diện bản cài. bindingId là UUID do BE cấp. Idempotency-Key là UUID nằm trong header |
| version, woVersion, expectedVersion, registrationSeq | Số nguyên dương trong JSON. registrationSeq chỉ có trong request A05 |
| page, assignmentNo, total, reworkCount, processingSeconds | Số nguyên không âm khi có dữ liệu. size từ 1 đến 100. Thời gian xử lý chưa có thì null |
| data của FCM | Mọi giá trị đều là chuỗi. Chuyển ticketId sang số sau khi kiểm tra để mở T03 |

**Ví dụ tra đúng máy** — User.id = 31, Device.id = 51. A06 gọi `GET /users/31/devices`. A07 và A08 dùng `/devices/51` và `/devices/51/test-push`. A02 trên app dùng deviceId và bindingId dạng chuỗi, không dùng số 51.

### Trạng thái và nút hợp lệ

| Trạng thái | Hành động | Kết quả |
|---|---|---|
| WAITING_CD | CD giao T04 hoặc từ chối T05 | WAITING_FT hoặc REJECTED_BY_CD |
| WAITING_FT | FT nhận T06 hoặc từ chối T05 | IN_PROGRESS hoặc WAITING_CD |
| IN_PROGRESS | FT tạm dừng T07, xin URL T09 hoặc nộp T10 | PAUSED, giữ IN_PROGRESS hoặc PENDING_APPROVAL |
| PAUSED | FT tiếp tục T08 | IN_PROGRESS |
| PENDING_APPROVAL | CD gọi T11 với ok hoặc not_ok | CLOSED hoặc WAITING_FT |
| CLOSED, REJECTED_BY_CD | Chỉ đọc theo quyền | Không mở lại |

Tạo tay có FT và lịch có FT hợp lệ tạo rồi giao trong một lần gọi. Kết quả WAITING_FT, version 2, assignmentNo 1. Tạo chưa giao là WAITING_CD, version 1, assignmentNo 0. Mỗi lần giao mới tăng assignmentNo, kể cả giao lại cùng người. Sau not_ok bắt buộc T06 trước T10.

## 2. Mẫu dùng chung

**WO** — Dùng trong danh sách, các lệnh thay đổi và phản hồi nhận cảnh báo. `lastReworkReason` là lý do không duyệt cho lượt đang làm lại, giữ đến khi hoàn thành lượt đó. Các trường id không liên quan trả null.

```json
{
  "ticketId":101,"woCode":"WO-000101","source":"ALARM",
  "sourceSystem":"GNOC","externalTicketId":"TK001","scheduleId":null,"scheduledAt":null,
  "title":"Mất nguồn BTS","description":null,"targetObject":"BTS_HN_01",
  "priority":"P2","status":"WAITING_FT",
  "cdUserId":20,"ftUserId":31,"ftName":"FT A",
  "assignmentNo":1,"version":2,"lastReworkReason":null,
  "dueAt":"2026-12-17T04:00:00Z","createdAt":"2026-12-17T02:00:00Z","closedAt":null
}
```

**T03 — Chi tiết** có toàn bộ trường WO và thêm ba mảng alarms, evidences, events. Đoạn sau chỉ minh họa phần bổ sung tại version 4 khi FT đã nộp lần 1. Mảng events được rút gọn trong ví dụ, API trả đủ. Event có actorType CD, FT, SYSTEM hoặc SOURCE. actorId có thể null cho SYSTEM và SOURCE.

- **alarms** tăng theo receivedAt rồi ID bản ghi. Một alarm mới cùng ticket làm tăng version WO, có thể tăng mức ưu tiên. Không có sự kiện chuyển trạng thái riêng cho thay đổi này.
- **evidences** giảm theo assignmentNo. reworkReason là lý do CD từ chối chính lượt nộp này, null nếu không bị trả. reworkedAt là thời điểm trả hoặc null. Không dùng lastReworkReason để thay thế lịch sử. images[] có objectKey, getUrl, expiresAt, errorCode. Khi không ký được URL, hai trường URL và thời hạn là null, errorCode là STORAGE_UNAVAILABLE, T03 vẫn trả 200.
- **events** tăng theo woVersion. Các action là CREATED, ASSIGNED, CD_REJECTED, FT_REJECTED, ACCEPTED, PAUSED, RESUMED, COMPLETED, REASSIGNED, APPROVED. Thời điểm và số lượt giúp ghép sự kiện và bằng chứng. Không yêu cầu phiên bản phải liên tiếp.
- ADMIN và CD thấy đủ bằng chứng. FT chỉ đọc WO đang thuộc mình, kể cả WO đã đóng, chỉ thấy ảnh và mô tả của các lượt do mình nộp. Lý do yêu cầu làm lại được trả cho FT mới qua lastReworkReason khi còn đang làm lại. Không đưa link ảnh vào event.

```json
{
  "alarms":[{"externalAlarmId":"A1","alarmCode":"POWER_FAIL","targetObject":"BTS_HN_01","severity":"MAJOR","receivedAt":"2026-12-17T02:00:00Z"}],
  "evidences":[{"assignmentNo":1,"submittedBy":31,"description":"Đã kiểm tra nguồn","images":[],"submittedAt":"2026-12-17T02:05:00Z","reworkReason":null,"reworkedAt":null}],
  "events":[{"id":204,"actorType":"FT","actorId":31,"actorName":"FT A","ftUserId":31,"action":"COMPLETED","fromStatus":"IN_PROGRESS","toStatus":"PENDING_APPROVAL","assignmentNo":1,"woVersion":4,"reason":null,"createdAt":"2026-12-17T02:05:00Z"}]
}
```

**Tài khoản, thiết bị và lịch** — Ba mẫu độc lập, dùng đúng đối tượng bên trong cho mỗi kiểu. `User` không có mật khẩu, `Device` không trả token. `bindingId` chỉ trả khi FT đăng ký thành công, bỏ qua trên danh sách quản trị.

```json
{
  "User":{"id":31,"username":"ft.a","fullName":"FT A","phone":null,"role":"FT","isActive":true},
  "Device":{"id":51,"userId":31,"deviceId":"install-a","deviceName":"Máy A","platform":"ANDROID","isActive":true,"hasPushToken":true,"lastSeenAt":"2026-12-17T02:00:00Z","bindingId":"7a55d363-8bfc-4abc-82d7-8970d2a595cd"},
  "Schedule":{"id":7,"title":"Kiểm tra nguồn BTS","priority":"P3","ftUserId":31,"ftName":"FT A","durationMinutes":60,"cronExpr":"0 */5 * * * *","isActive":true,"nextRunAt":"2026-12-17T02:05:00Z","version":2}
}
```

## 3. Tài khoản và thiết bị

| Mã và endpoint | Ai gọi | Đầu vào mẫu | Kết quả |
|---|---|---|---|
| A01 `POST /auth/login` | Công khai | `{"username":"ft.a","password":"<mật khẩu thử>"}` | 200 với accessToken, expiresAt, user kiểu User |
| A02 `POST /auth/logout` | Đã đăng nhập | Khi gỡ liên kết gửi `{"deviceId":"install-a","bindingId":"7a55d363-8bfc-4abc-82d7-8970d2a595cd"}`, khi chỉ kết thúc phiên gửi `{}` | 204 không body. Chỉ thu hồi đúng liên kết máy của phiên hiện tại, gọi lại an toàn |
| A03 `GET /users` | ADMIN, CD | `?role=FT&isActive=true&page=0&size=20` | `Page<User>`. ADMIN lọc CD, FT. CD chỉ lấy FT đang hoạt động, ẩn phone |
| A04 `POST /users` | ADMIN | `{"username":"ft.c","fullName":"FT C","role":"FT","password":"<mật khẩu mới>"}` | 201 User. Cho phép phone tùy chọn, role CD hoặc FT, trùng username trả 409 |
| A05 `POST /devices` | FT | `{"deviceId":"install-a","deviceName":"Máy A","platform":"ANDROID","pushToken":"mock-a","registrationSeq":12}` | 200 RegisteredDeviceDto với bindingId mới. Số cũ hoặc trùng trả 409 STALE_DEVICE_REGISTRATION |
| A06 `GET /users/{id}/devices` | ADMIN | ID nhân viên | `Page<Device>` không kèm bindingId |
| A07 `DELETE /devices/{id}` | ADMIN | ID số của dòng Device, không phải deviceId | 204, vô hiệu hóa và xóa token. Máy đã gỡ vẫn trả 204 nếu dòng còn |
| A08 `POST /devices/{id}/test-push` | ADMIN | `{}` | 202 `{"mode":"MOCK","result":"RECORDED","deviceId":"install-a"}`. FCM trả FCM và QUEUED. Máy không dùng được trả 409 |
| A09 `GET /users/{id}/history` | ADMIN, CD | `?from=2026-12-01&to=2026-12-18&page=0&size=20` | 200 `Page<HistoryRow>`. id là user ID của FT. Xem mục 3.1 |

A04 yêu cầu fullName 1–160 ký tự, phone tùy chọn tối đa 32. A05 yêu cầu deviceId 1–128, deviceName 1–160, platform ANDROID, pushToken là null hoặc chuỗi 1–1.000 ký tự và registrationSeq. A06 cho biết hasPushToken, không trả token, bindingId hay registrationSeq.

### Đăng ký thiết bị A05 và đăng xuất A02

`RegisterDeviceRequest` có đúng năm trường dưới đây. `pushToken` bắt buộc có mặt, được phép null. Số thứ tự thuộc về một deviceId trên một bản cài, dùng chung qua mọi tài khoản. Không gửi sequence vào A02, A06, A07 hoặc A08.

```json
{
  "deviceId": "install-a",
  "deviceName": "Máy A",
  "platform": "ANDROID",
  "pushToken": "mock-a",
  "registrationSeq": 12
}
```

1. Lần đầu bắt đầu từ 1. Mỗi ý định đăng ký, đổi tài khoản, đổi token hoặc đổi quyền thông báo phải tăng và lưu bền vững `registrationSeq` trước khi gửi. Một nơi duy nhất cấp số trong app. Giữ deviceId cùng bộ đếm qua đăng xuất và khởi động lại. Không dùng đồng hồ, số phiên JWT hay version WO. Cho phép bỏ qua số chưa gửi.
2. BE chỉ chấp nhận số mới lớn hơn số đã lưu của đúng deviceId. Dòng mới coi số trước là 0. Kiểm tra và cập nhật trong cùng giao dịch trước khi đổi chủ hoặc gỡ token trùng. Khi thành công trả 200 RegisteredDeviceDto như mẫu Device ở mục 2, có bindingId mới, không trả token hoặc registrationSeq. A02 và A07 không xóa mốc số đã nhận.
3. Thiếu, null hoặc ngoài khoảng 1–999999999999999 trả 422 VALIDATION_ERROR tại registrationSeq. Chuỗi, boolean hoặc số có phần lẻ trả 400 BAD_REQUEST. Số bằng hoặc nhỏ hơn số đã nhận trả 409 STALE_DEVICE_REGISTRATION, kể cả lặp lại cùng payload. Không đổi dữ liệu và không tiết lộ ai đang dùng máy.
4. Bỏ phản hồi thuộc phiên cũ. Không tự cấp số mới cho lệnh cũ. Nếu mất phản hồi, chỉ phiên đang đăng nhập được chủ động đăng ký lại với trạng thái quyền và token hiện tại, dùng số lớn hơn rồi giữ bindingId vừa trả. Không tự lặp vô hạn khi gặp 409. Nếu mất cặp deviceId và bộ đếm, gỡ liên kết cũ trong môi trường demo và cấp cặp mới thay vì reset số trên cùng ID.
5. A02 với cặp hợp lệ của chủ hiện tại gỡ đúng liên kết. Cặp cũ vẫn trả 204 và không ghi. Nếu logout lúc offline hoặc chưa có bindingId xác nhận, không báo đã gỡ máy. Nhờ ADMIN kiểm tra lại qua A06 trước khi dùng chung máy. Bộ đếm ngăn A05 cũ tới sau A05 mới trên cùng bản cài. Không bảo đảm thu hồi push đã gửi hoặc hủy một yêu cầu đang bay khi chưa có đăng ký mới hơn.

**Ca đối chiếu** — Máy X có A ở số 10. A05 của A số 11 bị chậm. B đăng ký số 12 trước và nhận binding mới. A số 11 đến sau phải nhận lỗi dưới đây. A02 với binding của A không gỡ B. ADMIN gọi A06 kiểm tra chủ rồi thử gửi đến B.

```json
{"code":"STALE_DEVICE_REGISTRATION","message":"Yêu cầu đăng ký thiết bị đã cũ.","fieldErrors":[],"currentVersion":null,"traceId":"demo-device-11"}
```

Tên đăng nhập 3–64 ký tự, dùng chữ thường, chữ số, chấm, gạch ngang hoặc gạch dưới. Mật khẩu mới 12–128 ký tự theo đề xuất demo. Lỗi tài khoản tắt hoặc sai thông tin trả cùng 401. JWT có hạn đề xuất 8 giờ. A02 với đối tượng JSON `{}` không tác động vào thiết bị. Bản demo dùng JWT stateless, đăng xuất không thu hồi mọi bản sao JWT đã cấp.

**Ví dụ danh sách FT của CD**

```json
{"items":[{"id":31,"username":"ft.a","fullName":"FT A","phone":null,"role":"FT","isActive":true}],"page":0,"size":20,"total":1}
```

### 3.1. A09 — Lịch sử làm việc của FT

**Một dòng cho mỗi cặp FT–WO**. Cả hai ngày là bắt buộc, định dạng YYYY-MM-DD. Thiếu ngày hoặc sai định dạng trả 400 BAD_REQUEST. Lọc theo ngày giao lượt, gồm cả hai đầu theo giờ Việt Nam. from sau to trả 422 VALIDATION_ERROR. Người dùng không tồn tại hoặc không phải FT trả 404. ADMIN và CD tra được cả FT đã ngừng hoạt động nếu biết ID. A03 của CD vẫn chỉ cung cấp FT hoạt động để giao.

Ví dụ B được giao hai lần. B nhận 09:00, nộp 09:10, bị trả 09:20. B nhận lại 09:25 và nộp 09:32 theo giờ Việt Nam. Tổng cộng **1.020 giây (17 phút)**, một lần bị trả. Dữ liệu dưới đây dùng UTC.

```json
{
  "items":[{
    "ftUserId":32,"ticketId":205,"woCode":"WO-000205","title":"Kiểm tra nguồn",
    "status":"CLOSED","assignedAt":"2026-12-17T01:58:00Z",
    "acceptedAt":"2026-12-17T02:00:00Z","completedAt":"2026-12-17T02:32:00Z",
    "closedAt":"2026-12-17T02:35:00Z","processingSeconds":1020,
    "reworkCount":1,"rejectionReason":null,
    "attempts":[
      {"assignmentNo":2,"assignedAt":"2026-12-17T01:58:00Z","acceptedAt":"2026-12-17T02:00:00Z",
       "completedAt":"2026-12-17T02:10:00Z","processingSeconds":600,
       "rejectedAt":null,"rejectionReason":null,"reworkedAt":"2026-12-17T02:20:00Z","reworkReason":"Cần ảnh mới"},
      {"assignmentNo":3,"assignedAt":"2026-12-17T02:20:00Z","acceptedAt":"2026-12-17T02:25:00Z",
       "completedAt":"2026-12-17T02:32:00Z","processingSeconds":420,
       "rejectedAt":null,"rejectionReason":null,"reworkedAt":null,"reworkReason":null}
    ]
  }],
  "page":0,"size":20,"total":1
}
```

- Chỉ lấy các lượt **được giao trong khoảng lọc**. Trả kết quả sau đó của các lượt này kể cả ngoài khoảng. Sắp dòng theo lần giao gần nhất trong khoảng giảm dần, rồi ticketId giảm. Phân trang sau khi nhóm. attempts tăng theo assignmentNo.
- assignedAt là lần giao đầu trong tập lọc, acceptedAt là lần nhận đầu có giá trị, completedAt là lần nộp cuối có giá trị. status và closedAt là trạng thái và thời điểm kết thúc toàn WO. Chưa có mốc thì null.
- processingSeconds là tổng số giây nguyên từng lượt có đủ hai mốc nhận và nộp, gồm lúc pause. Không có lượt hoàn thành thì null. Không cộng thời gian chờ CD hoặc lượt chưa nộp. reworkCount tính cho người **đã nộp**, kể cả khi CD chuyển người. Không dùng FT hiện tại để suy ra người bị trả.
- FT từ chối nhận vẫn có dòng, rejectedAt và rejectionReason nằm trong lượt. rejectionReason ở dòng tổng là lý do FT từ chối gần nhất trong tập lọc hoặc null. Lý do CD không duyệt nằm ở reworkReason của lượt nộp. Lịch sử không cấp lại quyền đọc T03 cho FT cũ.

## 4. WO và bằng chứng

| Mã và endpoint | Ai gọi | Đầu vào mẫu | Kết quả |
|---|---|---|---|
| T01 `POST /tickets` | CD | `{"title":"Kiểm tra trạm","priority":"P2","dueAt":"2026-12-21T04:00:00Z","ftUserId":31}` | 201 WO. Bỏ ftUserId thì WAITING_CD. Có FT thì WAITING_FT và 2 sự kiện. Cần Idempotency-Key |
| T02 `GET /tickets` | ADMIN, CD, FT | `?status=IN_PROGRESS,PAUSED&priority=P2&page=0&size=20` | `Page<WO>`. FT luôn bị giới hạn theo người nhận |
| T03 `GET /tickets/{id}` | ADMIN, CD, FT đích | ID nội bộ, không nhận page, size, sort | 200 WoDetailDto, không bọc Page. Trả đủ alarms, evidences và events theo quyền, mảng rỗng dùng []. Không trả raw payload |
| T04 `POST /tickets/{id}/assign` | CD | `{"expectedVersion":1,"ftUserId":31,"dueAt":"2026-12-21T04:00:00Z"}` | 200 WO ở WAITING_FT. Chỉ gửi dueAt khi WO chưa có hạn |
| T05 `POST /tickets/{id}/reject` | CD hoặc FT đích | `{"expectedVersion":2,"reason":"Ngoài địa bàn"}` | WO sau S03 hoặc S04. Trả xác nhận gọn khi FT vừa mất quyền, xem dưới |
| T06 `POST /tickets/{id}/accept` | FT đích | `{"expectedVersion":2}` | WO sau S05 |
| T07 `POST /tickets/{id}/pause` | FT đích | `{"expectedVersion":3,"reason":"Chờ cấp điện"}` | WO sau S06 |
| T08 `POST /tickets/{id}/resume` | FT đích | `{"expectedVersion":4}` | WO sau S07 |
| T09 `POST /tickets/{id}/evidence-upload-urls` | FT đích đang làm | Xem ví dụ dưới | 200 danh sách liên kết, không chuyển trạng thái hay tăng version |
| T10 `POST /tickets/{id}/complete` | FT đích | `{"expectedVersion":5,"description":"Đã khắc phục","imageKeys":[]}` | 200 WO ở PENDING_APPROVAL |
| T11 `POST /tickets/{id}/approve` | CD | `{"expectedVersion":6,"decision":"ok"}` hoặc `{"expectedVersion":6,"decision":"not_ok","reason":"Chụp rõ cầu dao","ftUserId":32}` | WO sau S10 hoặc S09. Không gọi assign lần hai |

- T01 bắt buộc title, priority, dueAt. Cho phép description, targetObject và ftUserId tùy chọn. Không nhận source, status, actor hoặc approvalMode. Tên 1–200 ký tự, mô tả tối đa 2.000, đối tượng tối đa 160. Lý do sau trim 1–500. FT đích phải hoạt động.
- T01 luôn cần dueAt. T04 bắt buộc dueAt khi WO chưa có hạn. Thiếu hạn bắt buộc hoặc hạn mới không sau giờ server trả 422 VALIDATION_ERROR. Ví dụ ngày giờ là dữ liệu minh họa, khi thử hãy chọn hạn tương lai. T04 với WO đã có hạn chỉ gửi `{"expectedVersion":3,"ftUserId":32}`, gửi lại dueAt trả 422. Từ chối nhận, tạm dừng, làm lại và giao lại không đổi hạn, kể cả quá hạn. Chỉ WO cảnh báo chưa được giao có thể chưa có hạn, gồm cả trường hợp CD từ chối ngay.
- T02 nhận bộ lọc `status` nhiều enum ngăn bởi dấu phẩy, `source`, `priority`, `ftUserId`, `woCode` tìm gần đúng, `overdue=true` và `sort=priority,asc` hoặc `sort=createdAt,desc`. Mặc định theo P1 đến P4, rồi hạn tăng dần với null cuối, sau đó ticketId tăng. FT không thể đổi phạm vi bằng ftUserId.
- T05 nếu FT trả việc, trả riêng `{"ticketId":101,"version":3,"status":"WAITING_CD"}`, sau đó đọc lại sẽ 404. Nếu CD từ chối, trả WO. T11 khi ok không nhận ftUserId. Khi not_ok bắt buộc cả FT và lý do.
- T10 nhận tối đa 5 ảnh, mô tả tối đa 2.000 ký tự. T10 mặc định thiếu description là null, thiếu imageKeys là []. Chấp nhận mô tả có chữ hoặc ít nhất một khóa hợp lệ. Không chấp nhận URL, key trùng, ảnh đã dùng ở lượt cũ hoặc key do FT khác xin. Nếu một khóa sai, từ chối cả lần gửi, báo trường lỗi.

**T03 — ví dụ một lượt bị trả**, trích từ evidences của CD sau khi yêu cầu làm lại. FT mới chỉ nhận lastReworkReason trong thời gian làm lại, không nhận dữ liệu ảnh của FT trước. Khi không còn quyền, các lần gọi T03 mới trả 404. URL đã cấp có thể còn hiệu lực tới expiresAt.

```json
{
  "assignmentNo":1,"submittedBy":31,"description":null,
  "images":[{"objectKey":"final/101/1/batch1/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg","getUrl":"http://192.168.1.20:9000/wo-demo/final/101/1/batch1/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg?sig=example","expiresAt":"2026-12-17T02:30:00Z","errorCode":null}],
  "submittedAt":"2026-12-17T02:10:00Z","reworkReason":"Chụp rõ cầu dao","reworkedAt":"2026-12-17T02:20:00Z"
}
```

**T09 — xin 1 đến 5 URL**

**Điều kiện ảnh cho cả hai phía** — Mỗi ảnh JPEG hoặc PNG có từ 1 đến 5.242.880 byte và chiều rộng × chiều cao tối đa **20.000.000 pixel**, tối đa 5 ảnh. App thu nhỏ giữ tỷ lệ trước khi đo số byte và gọi T09. Ví dụ 6000 × 4000 thu về 4800 × 3200 rồi kiểm tra lại dung lượng. T09 chỉ nhận contentType và sizeBytes của từng file. T10 kiểm tra byte và kích thước thực trong kho. Nếu ảnh vượt giới hạn, trả 422 INVALID_IMAGE tại imageKeys, không ghi một phần. Không thêm width hoặc height vào request.

**Xung đột sau PUT** — Alarm mới cùng ticket có thể tăng version. T10 dùng version cũ trả 409 VERSION_CONFLICT, không tạo bằng chứng hoặc COMPLETED. Đọc lại T03. Nếu vẫn đúng FT, đúng lượt, IN_PROGRESS thì giữ nháp, cho FT xem lại và xác nhận, xin T09 mới cho ảnh, PUT lại rồi T10 với version đã xác nhận. Nếu mất quyền hoặc đổi lượt thì bỏ nháp cũ. Nếu T10 mất phản hồi thì kiểm tra đã nộp chưa trước khi gửi tiếp.

```json
{"expectedVersion":5,"files":[{"contentType":"image/jpeg","sizeBytes":183210}]}
```

```json
{"uploads":[{"objectKey":"tmp/101/1/31/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg","putUrl":"http://192.168.1.20:9000/wo-demo/tmp/101/1/31/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg?sig=example","headers":{"Content-Type":"image/jpeg"},"expiresAt":"2026-12-17T02:15:00Z"}]}
```

Trả theo thứ tự files. URL ví dụ không có chữ ký thật. PUT trực tiếp nội dung nhị phân với header được trả về, không multipart và không đính JWT. Chỉ gửi key sau PUT 2xx. T09 không tăng version. Nếu một file lỗi, thử lại hoặc chủ động bỏ file lỗi. Link đọc và ghi tối đa 600 giây, sử dụng expiresAt. Chỉ cho phép image/jpeg và image/png. Sau khi PUT thành công, **chỉ gửi ảnh** bằng T10 như sau.

```json
{"expectedVersion":5,"imageKeys":["tmp/101/1/31/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg"]}
```

## 5. Cảnh báo và thống kê

N01 dành cho ADMIN và CD mô phỏng nguồn trong demo. Form nhập nguồn, mã, đối tượng, mức độ có thể tự điền thêm title và hai ID. Với một lần tạo mới, sinh ID một lần và giữ nguyên nếu gửi lại sau lỗi mạng. Khi muốn thử thêm cảnh báo cùng WO, giữ externalTicketId và thay externalAlarmId.

| Mã và endpoint | Đầu vào | Kết quả |
|---|---|---|
| N01 `POST /alarms` | Bản tin dưới đây | 201 WO mới, 200 WO hiện tại khi thêm cảnh báo hoặc nhận lại. Giữ thông tin WO cũ, có thể nâng ưu tiên |
| D01 `GET /dashboard/summary` | ADMIN hoặc CD, không body | 200 theo ví dụ, trả đủ các khóa kể cả khi đếm bằng 0 |

```json
{"sourceSystem":"GNOC","externalTicketId":"TK001","externalAlarmId":"A1","alarmCode":"POWER_FAIL","targetObject":"BTS_HN_01","severity":"MAJOR","title":"Mất nguồn BTS"}
```

N01 cần đủ các trường mẫu. sourceSystem tối đa 40 ký tự, trim và chuyển hoa. Hai ID tối đa 128 ký tự mỗi trường, trim và phân biệt hoa thường. alarmCode tối đa 80, targetObject tối đa 160, title tối đa 200. CRITICAL (nghiêm trọng) → P1, MAJOR (cao) → P2, MINOR (trung bình) → P3, WARNING (thấp) → P4.

- Nguồn và ID ticket mới tạo WAITING_CD, dueAt null, version 1. Hai ticket khác ID cùng trạm vẫn độc lập.
- Alarm mới cùng ticket mở thêm một phần tử alarms, tăng version đúng một lần và chỉ nâng mức ưu tiên nếu nặng hơn. Ví dụ T1/A1 P2, T1/A2 P1 thì T1 lên P1. Gửi lại A2 không thay đổi gì. Không đổi trạng thái, lượt giao hoặc phát thêm push.
- Cùng ID alarm gửi lặp hoặc ticket đã kết thúc luôn trả WO cũ, không thêm lịch sử. Sự cố mới sau đóng phải có ID ticket mới. Chưa có đồng bộ ngược về nguồn trong bản demo.
- D01 luôn có đủ các khóa, kể cả giá trị 0. Hai hàng chờ lấy từ byStatus.WAITING_CD và byStatus.PENDING_APPROVAL. cdQueue bằng tổng hai số đó. overdue loại WO không hạn, đã đóng hoặc CD từ chối, chỉ đếm dueAt nhỏ hơn giờ server.

```json
{"total":2,"byStatus":{"WAITING_CD":1,"WAITING_FT":0,"IN_PROGRESS":0,"PAUSED":0,"PENDING_APPROVAL":1,"CLOSED":0,"REJECTED_BY_CD":0},"byPriority":{"P1":0,"P2":1,"P3":1,"P4":0},"bySource":{"ALARM":1,"MANUAL":1,"SCHEDULED":0},"overdue":0,"cdQueue":2}
```

## 6. Lịch định kỳ — chỉ ADMIN

| Mã và endpoint | Đầu vào mẫu | Kết quả |
|---|---|---|
| L01 `GET /schedules` | `?page=0&size=20` | 200 `Page<Schedule>` |
| L02 `POST /schedules` | `{"title":"Kiểm tra nguồn BTS","priority":"P3","ftUserId":31,"durationMinutes":60,"cronExpr":"0 */5 * * * *","isActive":true}` | 201 Schedule, tính nextRunAt |
| L03 `PATCH /schedules/{id}` | `{"expectedVersion":2,"isActive":false}` | 200 Schedule. Sửa ít nhất một trong sáu trường tạo. Tính lại mốc chạy khi cronExpr đổi hoặc lịch được bật lại, tăng version |
| L04 `POST /schedules/{id}/run-now` | `{}` và Idempotency-Key | 201 WO. Cho phép cả lịch tắt. Không đổi nextRunAt. Lặp cùng khóa trả 200 |

L02 yêu cầu đủ sáu trường. title 1–200 ký tự, cronExpr tối đa 120 ký tự, định dạng Spring 6 trường, theo Asia/Ho_Chi_Minh. durationMinutes là số nguyên từ 1 đến 525600. ftUserId là FT hoạt động. Khi cấu hình sai người nhận trả 422 INVALID_FT. L03 kiểm tra FT trên cấu hình sau sửa. Cho phép lệnh chỉ tắt lịch có FT đã bị khóa.

- L02 trả version 1. Lịch bật có nextRunAt là lần chạy đầu sau giờ server, lịch tắt trả null. Khi máy bỏ lỡ nhiều mốc, chỉ sinh một WO cho mốc cũ nhất rồi chuyển tới mốc đầu sau thời điểm chạy bù. Mỗi lần tự chạy tăng version lịch, L04 giữ nguyên version lịch.
- Mỗi lần sinh chụp lại thông tin lịch. dueAt = createdAt + durationMinutes, cả khi chạy bù. scheduledAt là mốc lịch gốc UTC khi sinh theo lịch và null khi Chạy ngay. Thay đổi lịch không sửa WO đã sinh.
- FT hoạt động nhận thẳng WAITING_FT và một yêu cầu ASSIGNED. Thiếu token không đổi chủ. Nếu FT mất hiệu lực sau khi lưu lịch, tạo WAITING_CD với hạn đã tính, ftUserId null, reason của CREATED là `SCHEDULE_FT_INACTIVE` và không phát push.
- Bị FT từ chối thì chuyển WAITING_CD, giữ hạn. Không gửi tiếp T04 sau L04 đã trả WAITING_FT. Thao tác Chạy ngay độc lập với lần chạy định kỳ cùng lúc.

## 7. Lỗi dùng chung và giao tiếp khi xung đột

```json
{"code":"VERSION_CONFLICT","message":"WO đã thay đổi. Hãy tải lại.","fieldErrors":[],"currentVersion":7,"traceId":"demo-41"}
```

`fieldErrors` là mảng `{"field":"reason","message":"Cần nhập lý do"}`. Chỉ trả currentVersion khi người gọi còn quyền và có xung đột phiên bản WO hoặc lịch, trường hợp khác null. Không trả stack trace, token hay khóa bí mật.

| HTTP | code | Hướng xử lý |
|---|---|---|
| 400 | BAD_REQUEST | Kiểm tra kiểu, tên trường, định dạng hoặc header bị thiếu |
| 401 | UNAUTHENTICATED | Xóa phiên cục bộ và đăng nhập lại |
| 403 | FORBIDDEN | Ẩn thao tác, báo thiếu quyền |
| 404 | NOT_FOUND | Bỏ WO đã mất quyền khỏi bộ nhớ và làm mới danh sách |
| 409 | VERSION_CONFLICT, INVALID_STATE | Tải lại, không tự lặp lệnh |
| 409 | KEY_REUSED, USERNAME_TAKEN, DEVICE_UNAVAILABLE | Báo đúng xung đột, không tự tạo yêu cầu mới |
| 409 | STALE_DEVICE_REGISTRATION | Chỉ A05. Bỏ yêu cầu cũ, kiểm tra phiên đang dùng máy, không tự phát lại |
| 422 | VALIDATION_ERROR, EVIDENCE_REQUIRED, INVALID_IMAGE, INVALID_FT, INVALID_CRON | Hiển thị cạnh trường, giữ dữ liệu hợp lệ |
| 503 | STORAGE_UNAVAILABLE, PUSH_UNAVAILABLE, WRITE_BUSY | Với WRITE_BUSY, kiểm tra lại kết quả trước khi thử lại. PUSH_UNAVAILABLE áp dụng khi gửi thử không thể xếp hàng. Không hoàn tác WO đã ghi |

**Thiết bị** — A05 luôn gửi registrationSeq theo mục 3. A05 trong chế độ FCM dùng token đăng ký FCM của thiết bị. Khi đổi tài khoản hoặc làm mới token, lưu bindingId mới trả về. A02 gửi cặp cũ không được gỡ liên kết mới. Mỗi máy đang hoạt động có token của FT đích nhận một yêu cầu gửi. Thiếu token không làm hỏng lệnh WO.

**Push nghiệp vụ** hiển thị mã WO, tiêu đề và ưu tiên. Phần data dùng chuỗi `{"type":"REASSIGNED","ticketId":"101","eventId":"209","woCode":"WO-000101","priority":"P2"}`. ASSIGNED, REASSIGNED, CLOSED mang ID dùng để truy vấn T03. TEST chỉ xác nhận thiết bị, dùng `{"type":"TEST"}` và không có ticketId. Không truyền URL ký hay thông tin xác thực.

## 8. Mã thao tác và kiểu dữ liệu

Tên operationId dùng trong OpenAPI 3.0.3 dự kiến. Kiểu Filter là tham số truy vấn. Dấu gạch ngang nghĩa là chỉ có path hoặc danh tính. EmptyRequest là JSON {}. Header và ID trên path không đưa vào body.

| Mã | operationId | Kiểu vào | Kiểu ra |
|---|---|---|---|
| A01 | login | LoginRequest | LoginResponse |
| A02 | logout | LogoutRequest | void |
| A03 | listUsers | UserFilter | UserPage |
| A04 | createUser | CreateUserRequest | UserDto |
| A05 | registerDevice | RegisterDeviceRequest | RegisteredDeviceDto |
| A06 | listDevices | DeviceFilter | DevicePage |
| A07 | removeDevice | - | void |
| A08 | testPush | EmptyRequest | TestPushResult |
| A09 | getFtHistory | HistoryFilter | HistoryPage |
| T01 | createTicket | CreateTicketRequest | WoDto |
| T02 | listTickets | TicketFilter | WoPage |
| T03 | getTicket | - | WoDetailDto |
| T04 | assign | AssignRequest | WoDto |
| T05 | reject | ReasonRequest | WoDto/ReturnReceipt |
| T06 | accept | VersionRequest | WoDto |
| T07 | pause | ReasonRequest | WoDto |
| T08 | resume | VersionRequest | WoDto |
| T09 | issueUploadUrls | UploadRequest | UploadBatch |
| T10 | complete | CompleteRequest | WoDto |
| T11 | approve | ApproveRequest | WoDto |
| N01 | receiveAlarm | AlarmRequest | WoDto |
| D01 | getSummary | - | SummaryDto |
| L01 | listSchedules | ScheduleFilter | SchedulePage |
| L02 | createSchedule | NewScheduleRequest | ScheduleDto |
| L03 | patchSchedule | PatchScheduleRequest | ScheduleDto |
| L04 | runScheduleNow | EmptyRequest | WoDto |

### Trường bắt buộc và quy tắc bổ sung

1. Request mặc định yêu cầu mọi trường mẫu trừ khi mô tả khác. `LogoutRequest` nhận đúng {} hoặc đủ cặp deviceId, bindingId. `LoginResponse` có accessToken chuỗi, expiresAt UTC và user kiểu UserDto. `DeviceFilter` chỉ có page và size. `RegisteredDeviceDto` thêm bindingId bắt buộc vào DeviceDto.
2. `CreateTicketRequest` bắt buộc title, priority và dueAt. `CompleteRequest` chỉ bắt buộc expectedVersion về mặt cấu trúc. Cả hai trường bằng chứng tùy chọn nhưng nội dung sau chuẩn hóa phải hợp lệ. Nếu imageKeys null hoặc vắng, dùng []. File trong UploadRequest cần contentType và sizeBytes số nguyên dương.
3. `ReasonRequest` gồm expectedVersion và reason. `ApproveRequest` dùng oneOf theo decision. ok chỉ có expectedVersion và decision. not_ok cần thêm reason và ftUserId. T05 trả oneOf gồm WoDto cho CD và ReturnReceipt đúng ba trường cho FT, không ghép key thừa. Trả 422 nếu thiếu lý do hoặc FT bắt buộc, 400 nếu gửi trường thừa.
4. L03 yêu cầu expectedVersion và ít nhất một trường thay đổi, không nhận null. L02 nhận đủ sáu trường. Kiểu định danh theo mục 1. Không dùng chuỗi cho số hoặc boolean trong JSON REST. Thời gian có offset, trả UTC. data của FCM chỉ dùng chuỗi.
5. Nếu thiếu trường yêu cầu về nghiệp vụ hoặc giá trị ngoài enum hợp lệ thì 422. Cú pháp, kiểu dữ liệu, ngày sai định dạng, tham số truy vấn không hỗ trợ hay khóa chống lặp sai dạng thì 400. JSON đúng kiểu với expectedVersion thiếu hoặc nhỏ hơn 1 trả 422. Page âm, size ngoài 1–100, sort ngoài danh sách hoặc query phân trang trên T03 trả 400 BAD_REQUEST. Mỗi loại Page trả đúng items/page/size/total.
6. `GET /users`, danh sách máy, lịch sắp theo ID tăng, thêm phân trang chung. `GET /tickets` mặc định theo ưu tiên, hạn và ticketId như mục 4, sort createdAt giảm thì id giảm để ổn định. CD gọi A03 mặc định chỉ FT hoạt động, yêu cầu role khác trả 403. FT lọc ftUserId khác trả trang rỗng với total 0.
7. Khi chuyển trạng thái, phản hồi luôn là trạng thái cuối transaction. Không trả entity JPA. Title, reason và mã định danh được trim. Mật khẩu và token không trim, không ghi log. Trong demo chỉ chấp nhận giá trị `ANDROID` cho thuộc tính `platform` của bản ghi thiết bị thử.
8. Định nghĩa schema request với additionalProperties false, phân biệt nullable và optional. Không gửi body với 204. Cấu hình lỗi bảo mật 401/403 cùng JSON với exception handler. Khi lỗi nội bộ ngoài dự kiến trả 500 INTERNAL_ERROR với traceId, không tiết lộ SQL hoặc exception.

### Mẫu để kiểm tra ba trường hợp hay sai

```json
{"accessToken":"<jwt-test>","expiresAt":"2026-12-17T10:00:00Z","user":{"id":20,"username":"cd.demo","fullName":"Điều phối","phone":null,"role":"CD","isActive":true}}
```

```json
{"expectedVersion":3,"description":null,"imageKeys":["tmp/101/1/31/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg"]}
```

```json
{"code":"EVIDENCE_REQUIRED","message":"Cần mô tả hoặc ảnh.","fieldErrors":[{"field":"description","message":"Nhập mô tả hoặc gửi ảnh."}],"currentVersion":null,"traceId":"case-q10"}
```

## 9. Hai chuỗi kiểm tra chung trước khi ghép

**Kịch bản A · Cảnh báo và nộp lại**

1. ADMIN và CD đăng nhập riêng. Gọi A03 lấy ID của hai FT. Mỗi FT đăng nhập A01, đăng ký A05 với registrationSeq mới và giữ riêng bindingId. Trong MOCK dùng token giả riêng, trong FCM chỉ dùng token thử hợp lệ.
2. CD gửi N01, nhận WAITING_CD v1. T04 giao A kèm hạn, v2. A từ chối T05, v3. CD giao B bằng T04 không gửi lại hạn, v4.
3. B nhận T06 v5, tạm dừng T07 v6, tiếp tục T08 v7 rồi nộp chữ T10 v8. CD không duyệt T11 với B và lý do, v9.
4. B nhận lại T06 v10. T09 và PUT không tăng version. B gửi T10 chỉ ảnh v11. CD duyệt T11 ok v12.
5. Kiểm tra CLOSED, 12 event, 2 lần nộp. A09 của A có lý do từ chối, của B có hai lượt và một lần bị trả. Bốn yêu cầu push nghiệp vụ lần lượt đến A, B, B, B. Không thêm alarm giữa các bước của ví dụ này.

**Kịch bản B · Lịch gán sẵn A**

1. ADMIN tạo L02 với A và 60 phút. Gọi L04 kèm khóa mới. Kỳ vọng 201, WAITING_FT v2 và hạn sau thời điểm tạo 60 phút. Thử lại cùng khóa trả 200, không tạo thêm WO hay push.
2. A từ chối, kiểm tra hàng chờ CD. CD giao B giữ hạn cũ. Thử thêm lịch có FT bị khóa sau khi lưu để phân biệt trường hợp không có token.
3. Nếu cần phản hồi thay đổi hợp đồng, ghi mã C hoặc endpoint, payload tối thiểu, kết quả mong đợi và lý do. Hai bên cập nhật cùng một phiên bản trước khi triển khai.
