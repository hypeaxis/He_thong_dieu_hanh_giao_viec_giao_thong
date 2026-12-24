# 06 · Xác thực, tài khoản, liên kết thiết bị và gửi thông báo

B03 phải chạy với `PUSH_PROVIDER=MOCK`, không cần tài khoản Firebase. B08 kiểm tra adapter FCM độc lập với dữ liệu giả hoặc token thử được cấp hợp lệ. Mọi vai trò đều kiểm tra được qua HTTP.

## 1. Chuỗi xác thực

1. Chỉ A01 công khai trong các API nghiệp vụ. Ngoài 26 API, giới hạn Swagger, tài liệu và health ở phạm vi thử nội bộ. Bảo vệ mặc định mọi route khác. Không bật đăng nhập form hoặc nhận vai trò từ header tùy ý.
2. Chuẩn hóa username bằng trim và chữ thường Locale.ROOT, 3–64 ký tự theo `[a-z0-9._-]+`. Không sửa khoảng trắng mật khẩu. Dùng Spring Security PasswordEncoder với PBKDF2, cấu hình cùng một encoder cho seed, tạo tài khoản và kiểm tra mật khẩu. Dùng salt ngẫu nhiên theo encoder, lưu giá trị có mã thuật toán. Đối chiếu [hướng dẫn lưu mật khẩu](https://docs.spring.io/spring-security/reference/features/authentication/password-storage.html).
3. Tài khoản sai, mật khẩu sai hoặc tài khoản tắt đều 401 UNAUTHENTICATED. Không trả trạng thái nội bộ của user. Không ghi mật khẩu, JWT hay hash vào log.
4. Đề xuất JWT ký HS256, chỉ chấp nhận thuật toán đã cấu hình. Dùng khóa ngẫu nhiên ít nhất 32 byte sau giải mã Base64, tách riêng từng môi trường. Thiếu hoặc sai định dạng khóa thì dừng khởi động. ACCESS_TOKEN_TTL=PT8H cho demo. Claim sub là ID user dạng chuỗi, role, iss=wo-backend, aud=wo-api, iat, exp, jti duy nhất. Token không chứa thông tin thiết bị hoặc mật khẩu.
5. Mỗi request kiểm chữ ký, hạn, issuer, audience và tài khoản còn hiệu lực. Nếu tài khoản tắt hoặc role đã đổi, không tiếp tục dùng quyền JWT cũ. Actor lấy từ SecurityContext. Chặn role ở route rồi kiểm lại ownership trong service. Trả cùng schema lỗi kể cả khi bị từ chối trước controller.
6. A02 trả 204. Body {} không hủy JWT đã cấp. Nếu có cặp liên kết hợp lệ, thu hồi đúng đích theo mục 3. Demo dùng JWT stateless, không hứa thu hồi toàn bộ token còn hạn. Ghi hạn chế trong README vận hành.

## 2. Ma trận quyền theo mã API

| Quyền | Mã | Ngoại lệ phải thử |
|---|---|---|
| Công khai | A01 | Chỉ nhận username và password |
| Đã đăng nhập | A02 | Không cho truyền userId để logout người khác |
| ADMIN | A04, A06, A07, A08, L01–L04 | A04 chỉ nhận CD hoặc FT, không tạo ADMIN |
| ADMIN hoặc CD | A03, A09, D01, N01 | A03 của CD chỉ liệt kê FT hoạt động, phone null. A09 tra được cả FT đã khóa theo ID. N01 chỉ ở demo/it |
| CD | T01, T04, T11 | Không cho ADMIN tự thay CD duyệt |
| FT | A05, T06–T10 | T06–T10 phải là FT được giao |
| CD hoặc FT | T05 | S03 cho CD hoặc S04 cho FT theo trạng thái, không nhận actorType từ body |
| ADMIN, CD, FT | T02, T03 | FT ngoài phạm vi trả danh sách rỗng hoặc 404 |

## 3. Thuật toán DeviceService

**Ba ID khác nhau.** id là khóa số Oracle dùng cho A07/A08. deviceId là định danh cài đặt opaque dùng cho A05. bindingId là chuỗi UUID do server sinh cho từng lần đăng ký thành công. pushToken là địa chỉ gửi riêng, không trả trong response.

1. A05 lấy FT từ JWT. Nhận deviceId, deviceName, platform ANDROID, pushToken có thể null và registrationSeq bắt buộc từ 1 đến 999999999999999. Dùng Long để phân biệt thiếu và 0, không ép chuỗi thành số. Thiếu, null hoặc ngoài miền trả 422 VALIDATION_ERROR. Sai kiểu hoặc có phần lẻ trả 400 BAD_REQUEST.
2. Trong giao dịch, tìm dòng theo deviceId kể cả khi không hoạt động và các dòng trùng token khác null. Khóa theo ID tăng, đọc lại dữ liệu sau khi khóa. So sánh registrationSeq với registration_seq của chính deviceId, coi chưa có dòng là 0. Nếu số gửi lên nhỏ hơn hoặc bằng mốc lưu, trả 409 STALE_DEVICE_REGISTRATION, currentVersion null. Không sửa chủ, token, binding, last_seen_at, số đã lưu hoặc thiết bị khác.
3. Chỉ sau khi vượt qua bước 2, nếu token thuộc dòng khác thì thu hồi token và tắt dòng đó, giữ mốc của dòng cũ và flush. Tạo mới hoặc cập nhật dòng đích với owner hiện tại, is_active=1, token, registration_seq, last_seen_at và bindingId UUID mới. Trả 200 với bindingId, không trả token hoặc registrationSeq. Dùng cùng đường ghi cho đăng ký đầu, đổi chủ, đổi quyền và đổi token.
4. Khi tranh chấp tạo mới UK_DEV_INSTALL hoặc UK_DEV_TOKEN, rollback, mở transaction mới và thực hiện lại từ bước 2 tối đa một lần với **nguyên số gửi lên**. Nếu thua mốc thì trả STALE_DEVICE_REGISTRATION. Nếu unique vẫn xung đột trả 409 DEVICE_UNAVAILABLE. Không chuyển chủ chỉ dựa vào việc request tới cuối.

A02, A07 và UNREGISTERED không xóa dòng hoặc hạ registration_seq. Client dùng một bộ đếm bền vững trên mỗi bản cài. Không dùng mốc này làm chứng cứ sở hữu vật lý.
- A02 có deviceId và bindingId thì dùng điều kiện đồng thời user_id, device_id, binding_id. Không khớp vẫn 204 và không ghi. A07 do ADMIN gọi, không xóa vật lý. Với liên kết còn tồn tại, đặt token null và is_active=0. Không tìm thấy dòng A07 trả 404.
- A05 có token null vẫn lưu máy, hasPushToken=false. Khi biến mất token, A08 trả 409 DEVICE_UNAVAILABLE và lệnh nghiệp vụ ghi NO_TARGET nếu không còn đích khác.

| Thứ tự thử | Kết quả |
|---|---|
| A05 của ft.a trên X với mock-x và số 10 | X có owner A, mốc 10 và binding x1 |
| A05 của A số 11 đang chậm, B trên X với mock-x số 12 tới trước | Vẫn một dòng X, owner B, mốc 12 và binding x2 khác x1 |
| A05 số 11 của A đến muộn hoặc phát lại số 12 | 409 STALE_DEVICE_REGISTRATION, không đổi X hoặc thiết bị khác |
| A02 của A cho X/x1 đến muộn | X/x2 không đổi |
| T01 giao cho A khi A chỉ từng dùng X | WO vẫn tạo, không gửi X |
| T01 giao cho B | Nhật ký MOCK có đúng X/x2, không có token thật |

**Giới hạn** — deviceId do bên gọi cung cấp không phải bằng chứng sở hữu vật lý. Không dùng dữ liệu thật trong demo. Tác vụ chờ phải kiểm lại liên kết, nhưng không thể thu hồi gói đã giao cho nhà cung cấp trước khi đổi tài khoản. Mốc chỉ sắp thứ tự các yêu cầu cùng deviceId. Nếu logout trước khi biết kết quả đăng ký, chưa có bằng chứng đã gỡ máy. Kiểm tra A06 trước khi thử đổi tài khoản. Không cho tác vụ phiên cũ tự cấp số mới để thử lại.

## 4. PushDispatcher

| Trigger | Loại | Người nhận hoặc điều kiện |
|---|---|---|
| S02 | ASSIGNED | FT mới được giao, kể cả SYSTEM giao từ lịch |
| S09 | REASSIGNED | FT đích mới hoặc chính FT cũ được yêu cầu làm lại |
| S10 | CLOSED | FT cuối sau khi CD duyệt |
| A08 | TEST | Chỉ dòng thiết bị được ADMIN chọn, không tạo event WO |

1. Trong transaction phát PushIntent bất biến gồm eventId, ticketId, woCode, assignmentNo, ftUserId, type, priority, title. Dùng [listener sau commit của Spring](https://docs.spring.io/spring-framework/reference/data-access/transaction/event.html). Không phát khi rollback. A08 là yêu cầu riêng không dựa vào WO.
2. Sau commit, xếp vào executor có giới hạn. Mặc định đề xuất 2 worker và 100 phần tử đợi. Tác vụ đọc lại bằng transaction khác, xác nhận đúng lượt và FT, bỏ lệnh giao đã lỗi thời. Chọn các dòng is_active=1, chủ active và token khác null. Với A08 giữ đúng id và binding đã nhận.
3. Kiểm tra lại binding ngay trước gửi. Loại trùng theo eventId, device row id và bindingId trong cùng tiến trình. Không giữ transaction Oracle trong khi gọi FCM. Đề xuất cache hữu hạn tối đa 10.000 khóa, hết sau 1 giờ. Không coi cache là bảo đảm giao đúng một lần.
4. MOCK ghi bản ghi kiểm thử có traceId, eventId, type, ticketId, userId, deviceRowId, kết quả, thời điểm, không ghi raw token. Cho phép test đọc bộ ghi trong process, không thêm endpoint debug. FCM dùng SDK, dữ liệu theo [file 04](./04-API-CONTRACT.md). A08 trả 202 chỉ khi MOCK đã ghi hoặc FCM xếp hàng thành công.
5. [Lỗi UNREGISTERED](https://firebase.google.com/docs/cloud-messaging/error-codes) chỉ thu hồi nếu user, binding và token hiện tại trùng snapshot cũ. Lỗi cấu hình, mạng hoặc quota không được xóa token. Bản demo ghi nhận lỗi, không retry vô hạn. Worker lỗi không biến giao dịch WO đã commit thành 500. Khi queue đầy, ghi FAILED cho sự kiện và trả 503 cho A08 nếu chưa nhận lệnh.
6. Phân biệt RECORDED, QUEUED, PROVIDER_ACCEPTED, FAILED, NO_TARGET và SKIPPED_STALE trong nhật ký. Provider chấp nhận không xác nhận đích đã nhận. Nếu tiến trình dừng sau commit và trước gửi, lệnh có thể mất. Hàng đợi bền vững cần thay đổi thiết kế dữ liệu, nằm ngoài phạm vi 7 bảng.

Cả hai chế độ ghi log có cấu trúc theo các trường ở bước 4, kèm mode và mã lỗi đã làm sạch nếu có. Không thêm bảng push. FT hợp lệ không có máy nhận thì ghi NO_TARGET cho sự kiện, không chuyển việc về CD. Trường hợp FT lịch mất hiệu lực không có S02 và không tạo ý định gửi.

## 5. Xác nhận hoàn tất

Chạy Q03–Q05, Q24–Q26, Q32 trong [bộ test](./12-TEST-PLAN.md). Bàn giao riêng bằng chứng MOCK, kiểm thử adapter FCM với stub và kết quả FCM thật nếu được cấp dự án. Chưa có credential thì chỉ đánh dấu phần FCM thật BLOCKED.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
