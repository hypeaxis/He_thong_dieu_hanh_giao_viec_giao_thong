# 13 · Kịch bản Postman độc lập cho Nguyễn Xuân Nam

Dùng quy trình này để tạo collection và kiểm tra từ HTTP ở B08. Đây là hướng dẫn thiết kế, không phải collection đã export. Tất cả mã API tra trong [file 04](./04-API-CONTRACT.md). Lần chạy đầu với `PUSH_PROVIDER=MOCK`. Không cần thiết bị vật lý. Cần một ảnh JPEG hoặc PNG thử không chứa dữ liệu nhạy cảm.

## 1. Bố cục và biến

Tạo `contracts/postman/WO-Backend.postman_collection.json` và `WO-Local.postman_environment.json`. Lưu tệp môi trường mẫu không có bí mật. Chọn folder theo trình tự dưới đây. Đặt biến tạm tại môi trường chạy riêng. Không tải payload thử, credential hay dữ liệu nội bộ lên dịch vụ khác.

| Biến | Tạo từ đâu | Dùng cho |
|---|---|---|
| baseUrl, runId | http://127.0.0.1:8080 và mã mới, ví dụ BE-20261217-01 | Đường dẫn, ID nguồn và tên tài khoản thử |
| adminPwd, cdPwd, aPwd, bPwd | Bí mật seed thực tế, chỉ giá trị cục bộ | A01 |
| jwtAdmin, jwtCd, jwtA, jwtB | accessToken của từng A01 | Chọn Authorization theo role ở từng request |
| idA, idB | user.id của A01 tương ứng | A06, A09, T01, T04, T11 |
| rowA, rowB | id số của Device do A05 trả | A07 và A08 |
| installA, installB, bindingA, bindingB | deviceId mỗi bản cài thử và bindingId mới nhất từ A05 | A02 app dùng đúng cặp, web gửi `{}` |
| seqA, seqB | Bộ đếm theo installA, installB, không theo user | A05 lưu số mới trước mỗi lần gửi, không đặt lại khi đổi user |
| mainId, mainCode, ver | ticketId, woCode và version của N01. Sau mỗi lệnh thành công cập nhật ver từ response | Chặng kiểm tra chính |
| fileSize, tempKey, putUrl | Kích thước file và uploads[0] trong T09 | PUT tệp và T10 |
| manualKey, runKey | Hai UUID riêng cho một lần tạo tay và một lần Chạy ngay | Header Idempotency-Key. Giữ lại khi retry |
| scheduleId, scheduleVersion | L02 trả id, version. L03 trả version mới | Sửa lịch, bật tắt và Chạy ngay |
| futureDue, fromDate, toDate | Tạo ISO UTC sau hiện tại 2 giờ, hai ngày YYYY-MM-DD theo giờ Việt Nam bao trọn lượt chạy | T01, T04, A09. Giữ nguyên hạn của cùng yêu cầu khi thử lại |

Không tái sử dụng biến mainId cho nhánh thử khác. Trong JSON, ID nội bộ, version, expectedVersion và registrationSeq là số, không bao bằng dấu nháy. deviceId, bindingId, externalTicketId và externalAlarmId là chuỗi, luôn đặt trong dấu nháy. Thử mã nguồn "00042" để kiểm tra giữ số 0 đầu. Một phản hồi lỗi không được ghi đè biến tốt cuối cùng. Khi thay runId, đặt lại khóa và dữ liệu tạm.

## 2. Folder 00 — xác thực bốn phiên

1. Gọi A01 bốn lần bằng admin.demo, cd.demo, ft.a và ft.b. Mỗi lần kỳ vọng 200, đúng role. Lưu token và ID tương ứng. Mỗi request trừ login và URL ký dùng Bearer token theo đúng vai trò.
2. Mỗi đợt dùng deviceId thử mới theo runId, số đầu 1. Gọi A05 với jwtA, installA, deviceName “Fixture A”, platform ANDROID, pushToken giả “mock-a-” ghép runId, registrationSeq=seqA dạng số. Lặp lại với B và máy riêng. Lưu id dòng và bindingId từ response. ADMIN gọi A06 bằng `GET /users/{{idA}}/devices` rồi kiểm tra rowA có trong items. Làm tương tự với B.
3. Gọi A08 bằng jwtAdmin đến từng row ID. Mỗi lần trả 202 RECORDED. Ghi mốc nhật ký mới sau TEST để không tính vào luồng chính. Dùng các token giả này duy nhất với MOCK.
4. Kiểm tra D01 và T02 bằng CD. Không giả định cơ sở dữ liệu trống vì có thể có các lượt trước.

## 3. Folder 01 — đường đi 12 sự kiện

N01 dùng mã nguồn GNOC, externalTicketId bằng runId ghép `-MAIN`, externalAlarmId A1, alarmCode POWER_FAIL, targetObject BTS_HN_01, severity MAJOR, title “Mất nguồn BTS”. Dùng ID nguồn mới ở mỗi lượt. Không thêm alarm trong đường đi này.

Ở mọi T04–T11 thêm `expectedVersion` lấy từ ver **trước khi gửi**. Các giá trị v trong cột kết quả giúp phát hiện sai. Không hardcode chúng làm dữ liệu đầu vào. Giữ nguyên lượt 2 sau tạm dừng. Sau mỗi bước có push, chờ recorder ghi kết quả trước khi chuyển bước để không bị bỏ qua vì ý định đã lỗi thời.

| Bước | Gọi bằng | Lệnh và dữ liệu thêm | HTTP, trạng thái và phiên bản sau lệnh |
|---:|---|---|---|
| 1 | CD | N01 theo bản tin trên | 201 WAITING_CD v1 |
| 2 | CD | T04 ftUserId=idA, dueAt=futureDue | 200 WAITING_FT v2 |
| 3 | A | T05 reason “Ngoài địa bàn” | 200 WAITING_CD v3, chỉ ba trường |
| 4 | CD | T04 ftUserId=idB, bỏ dueAt | 200 WAITING_FT v4 |
| 5 | B | T06 | 200 IN_PROGRESS v5 |
| 6 | B | T07 reason “Chờ cấp điện” | 200 PAUSED v6 |
| 7 | B | T08 | 200 IN_PROGRESS v7 |
| 8 | B | T10 description “Nguồn ổn định”, imageKeys=[] | 200 PENDING_APPROVAL v8 |
| 9 | CD | T11 decision not_ok, reason “Cần ảnh mới”, ftUserId=idB | 200 WAITING_FT v9 |
| 10 | B | T06, sau đó thực hiện T09 và PUT bên dưới | 200 IN_PROGRESS v10, cấp link không tăng version |
| 11 | B | T10 chỉ imageKeys chứa tempKey mới | 200 PENDING_APPROVAL v11 |
| 12 | CD | T11 decision ok | 200 CLOSED v12 |

**Tải ảnh giữa bước 10 và 11**

1. Lấy kích thước thực bằng `(Get-Item -LiteralPath '.\sample.jpg').Length` trong PowerShell. Với PNG thay tên file và MIME. T09 gửi một tệp thực, điền sizeBytes bằng fileSize, không lấy số byte ví dụ. Lưu tempKey và putUrl từ cùng phần tử uploads.
2. Tạo request PUT đến nguyên putUrl, chọn No Auth, body binary là file thực, header Content-Type khớp chính xác. Không dùng form-data. Không gửi JWT, không ghép baseUrl. Chỉ tiếp tục khi HTTP 2xx.
3. Ở bước 11, truyền tempKey chứ không truyền putUrl. Sau khi duyệt, CD gọi T03. GET riêng bằng getUrl với No Auth, đối chiếu nội dung đã gửi. Giữ URL tạm ở môi trường local và xóa trước khi xuất file.

**Đối chiếu** — CD gọi T03 có 12 sự kiện, hai evidence theo thứ tự 3 rồi 2, chỉ lượt 2 có reworkReason “Cần ảnh mới”. A gọi T03 trả 404, B gọi được. Bốn thông báo đến A, B, B, B. Gọi lại N01 giữ cùng ID, v12 và cùng số event.

Gọi `GET /users/{{idB}}/history?from={{fromDate}}&to={{toDate}}&page=0&size=20` bằng jwtCd. Tìm đúng mainId, duyệt thêm trang nếu cần. B có lượt 2 và 3, reworkCount=1. Đổi sang idA, thấy một lượt từ chối và rejectionReason “Ngoài địa bàn”. Không so thời gian chạy tay với số giây của fixture cố định.

## 4. Các folder còn lại

| Folder | Chuỗi cụ thể | Kết quả cần assert |
|---|---|---|
| 02 Manual | T01 có title, priority, dueAt=futureDue, ftUserId=idA, lặp manualKey rồi đổi title giữ key | 201 v2 → 200 cùng ticketId → 409 |
| 03 Reject | N01 ID mới -REJ, T05 bởi CD có reason, phát lại N01 | REJECTED_BY_CD, vẫn cùng ticketId và version |
| 04 Priority | N01 ID mới -PRIO, A1 MAJOR, A2 CRITICAL, lặp A2, A3 WARNING | 201 v1 P2, 200 v2 P1, 200 v2 P1, 200 v3 P1 |
| 05 Schedules | L02 theo file 04 với idA, L01, L03 tắt, L04 hai lần cùng runKey, L03 bật, đợi mốc thật | Một WO chạy ngay và một WO đúng lịch, đều WAITING_FT, hạn bằng giờ tạo + 60 phút. Dùng version mới nhất khi sửa |
| 06 Access | ADMIN A04 tạo FT C và thử trùng. C gọi A01 → A05 trên máy thử riêng có registrationSeq. ADMIN A06 theo user.id của C → A08 → A07 → A08 theo id dòng. C gọi A02 cặp cũ. Thử sai JWT, vai, chủ | 201, 409, 200, 200, 200, 202, 204, 409, 204. Ca sai trả 401, 403, 404 |
| 07 Summary | D01 so với T02 trên dữ liệu ổn định | Tổng từng nhóm khớp. cdQueue là tổng hai trạng thái quy định |
| 08 Device order | Tạo máy thử X độc lập. A đăng ký 10, B đăng ký 12, A gửi 11, B phát lại 12. A logout bằng cặp số 10. ADMIN tra A06 của B | 200, 200, 409, 409, 204, X vẫn thuộc B. Kiểm tra STALE_DEVICE_REGISTRATION. Gỡ máy thử sau ca |
| 09 Alarm during PUT | Tạo WO alarm khác, T04 kèm hạn, T06, T09, PUT. N01 với alarm mới cùng ticket. T10 version cũ, đọc T03 và xác nhận lại, T09 mới, PUT lại, T10 | 409 trước khi nộp lại. Cuối cùng một evidence và một COMPLETED. Không dùng WO của folder 01 |


## 5. Chạy lại và bàn giao

Tách folder cần ảnh thật khỏi chuỗi không cần tệp. Nếu runner không có tệp, ghi BLOCKED ca đó thay vì bỏ qua rồi tính PASS. Không dùng collection chạy tuần tự làm bằng chứng test cạnh tranh. Tác vụ đồng thời dùng hai connection như file 12.

Gỡ các máy thử của đợt trước hoặc logout đúng cặp sau khi đối soát để tránh gửi trùng đến máy giả cũ. Đặt runId mới, UUID mới, đăng nhập lại và chạy lần hai. Đọc lại mainId của đợt đầu sau khi khởi động lại. Lưu báo cáo dạng `runId / endpoint / actor / expected / actual / time / result`. Trước khi đóng gói, mở lại các tệp export và tìm accessToken, Authorization thật, chuỗi chữ ký, password và pushToken thật. Chỉ giữ tên biến, placeholder hoặc dữ liệu giả.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
