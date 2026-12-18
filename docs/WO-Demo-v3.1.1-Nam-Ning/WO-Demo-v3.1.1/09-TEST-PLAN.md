# 09 · 32 ca kiểm thử chung cho Nam và Ning

**Trạng thái ban đầu là NOT_RUN.** Mã E dùng cho nhóm tích hợp. Các bài Q của BE v1.1.1 là bộ riêng. QA nhận bản dựng, dùng API hoặc UI công khai và lưu bằng chứng, không sửa mã sản phẩm để làm ca thử qua.

## 1. Chuẩn bị

- Dùng mã đợt mới cho mỗi lần chạy. Tài khoản admin.demo, cd.demo, ft.a, ft.b có ID lấy qua A01/A03. Thêm FT C bằng A04 trong môi trường thử khi cần. Không gắn cứng ID. Dùng hai phiên web riêng và hai Android A/B. Mỗi máy có một bản cài và liên kết hợp lệ, không có máy thừa của FT thử trong ca đo đích.
- Đặt hạn mới ít nhất 2 giờ sau thời điểm thử. Ghi múi giờ, mode dữ liệu (FIXTURE hoặc HTTP), mode gửi (MOCK hoặc FCM), revision và API đích. Xác nhận thiết bị nào thuộc FT nào bằng A06. Gỡ các liên kết thử cũ của đợt này nếu cần và được phép.
- Tạo các WO thử độc lập qua T01 hoặc N01. Để có WO chờ duyệt, tạo tay có FT → FT nhận → nộp mô tả. Nếu cần user bị khóa, thời gian giả, lỗi storage hoặc phản hồi FCM đặc biệt, Nam chuẩn bị bằng fixture test cô lập. Không thêm API debug. Đo số thay đổi theo từng ticketId.

## 2. Ma trận thao tác

| Mã | Người chạy và cách làm | Kết quả phải thấy |
|---|---|---|
| E01 | Nam và Ning so 04, OpenAPI, 26 hàm client, preflight. Dùng mã nguồn "00042", user 31, Device 51, T03 có và không có page | 9 A, 11 T, 1 N, 1 D, 4 L. Đúng kiểu ID, không mất số 0 đầu. T02 dùng Page. T03 trả chi tiết, query page bị 400. Chỉ Origin được cấu hình |
| E02 | Web + app đăng nhập đúng và sai vai, thử JWT hết hạn, vào trực tiếp URL quản trị bằng CD | Web chỉ ADMIN/CD. FT dùng app. Sai vai không có dữ liệu, 401 buộc đăng nhập lại, ADMIN không duyệt |
| E03 | Trên bản cài thử độc lập, A đăng ký máy X số 10, trì hoãn A05 số 11. B đăng ký X số 12, sau đó cho số 11 đến, phát lại số 12 và A02 của A. Kiểm tra A06 rồi thử logout B | 11 và 12 phát lại trả 409 STALE_DEVICE_REGISTRATION. A02 cũ 204 không gỡ B. Chỉ B giữ X trước khi logout đúng liên kết. Logout B 204 ngắt liên kết. Logout web không gỡ máy |
| E04 | ADMIN A04 tạo FT C và thử trùng. C đăng nhập A01, A05 có registrationSeq trên máy thử riêng. ADMIN tra A06 bằng user.id C rồi A08, A07, A08 theo id dòng. C gọi A02 cũ | 201, 409, 200, 200, 200, 202 theo mode, 204, 409 DEVICE_UNAVAILABLE, 204. Không lộ token. Nếu dùng máy mượn phải phục hồi liên kết trước tổng duyệt |
| E05 | T01 thiếu hạn, hạn quá khứ, có hạn không FT, có FT, nhấn đúp rồi thử lại cùng khóa sau timeout | Sai hạn 422, WO hợp lệ v1 hoặc v2. Một ID cho một ý định. Thay nội dung giữ khóa trả 409 |
| E06 | Web lọc, tìm mã, đổi trang, đổi sort. App bốn tab và hai FT | Tổng và thứ tự đúng, trang mới không trộn, FT chỉ thấy việc của mình. PAUSED trong tab đang làm |
| E07 | Web ADMIN và CD xem chi tiết từ T03, app mở thông báo WO người khác | Đủ thông tin và lý do theo lượt. ADMIN chỉ xem. FT khác nhận 404, bỏ cache và không được cấp URL |
| E08 | CD giao alarm lần đầu không hạn rồi có hạn. FT trả, thử giao lại kèm hạn rồi bỏ | Thiếu hạn lúc đầu và gửi lại hạn đều 422 khi thử API. UI chỉ hỏi lần đầu. Giao lại giữ nguyên hạn dù quá hạn |
| E09 | T05 thiếu lý do rồi hợp lệ lần lượt với CD, FT ở đúng trạng thái | 422 nếu thiếu. CD kết thúc REJECTED_BY_CD, FT trả receipt WAITING_CD và mất quyền đọc |
| E10 | FT trả, CD giao lại. Thử T07 trước T06 với version hiện tại, sau đó T06, pause rỗng, pause hợp lệ, nộp khi pause, resume | T07 sớm trả 409 INVALID_STATE. Sau T06 phải có lý do mới được pause. PAUSED chỉ tiếp tục. T10 lúc pause trả 409 nếu đúng version. Hạn giữ nguyên |
| E11 | Bốn WO đang làm, nộp chữ, một ảnh, cả hai, chỉ khoảng trắng | Ba lần hợp lệ chờ duyệt, không tự đóng. Chỉ chữ không gọi T09. Rỗng bị chặn và API trả 422 |
| E12 | T09, PUT, T10, CD xem ảnh. Thử quá 5 tệp, quá 5 MiB, sai MIME và trùng key. So ảnh dưới 5 MiB có 5000 × 4000 và 6000 × 4000 pixel | Ảnh 20.000.000 pixel hợp lệ. App thu nhỏ ảnh 24 triệu trước khi đo byte. Gửi ảnh 24 triệu chưa xử lý qua API thử thì T10 trả 422 INVALID_IMAGE, không ghi một phần. PUT không JWT |
| E13 | Ngắt một PUT, thử link hết hạn và GET không ký được. Sau đó từ chối camera, nộp chỉ chữ | Giữ nháp, không gửi ngầm. Thử lại hoặc tự bỏ ảnh. T03 vẫn đọc được chữ, làm mới URL. Chỉ chữ hoạt động |
| E14 | Mất phản hồi sau khi T10 đã ghi, nhấn nút hai lần hoặc hai request cùng version | Đọc T03 xác minh, một evidence và một COMPLETED, không tự nộp thêm |
| E15 | T11 not_ok thiếu lý do hoặc FT rồi hợp lệ cho cùng B, nhận và nộp lại, CD duyệt | Thất bại 422 khi thiếu. Một S09, yêu cầu T06 lại, giữ cả hai lượt mới trước, đúng lý do. Đóng đúng một lần |
| E16 | Đổi người làm lại từ B sang C sau lượt có ảnh của B | B mất quyền T03. C thấy lý do hiện tại, không có key, link hoặc mô tả nộp của B. CD và ADMIN vẫn xem đủ lượt |
| E17 | N01 cùng mã và trạm với GNOC/T1, GNOC/T2 và NOCPRO/T1. Gửi lại T1 khi đã đóng và khi bị từ chối ở ca riêng | Ba WO độc lập, ticket cuối trả nguyên trạng kể cả alarm mới, không tăng version hoặc gửi thêm |
| E18 | N01 T1/A1 MAJOR, A2 CRITICAL, lặp A2, A3 WARNING. Lặp ca khi đang chờ duyệt | P2 v1, P1 v2, P1 v2, P1 v3 ở ca mới. Không đổi trạng thái, owner hay hạn, không thêm event chuyển trạng thái |
| E19 | ADMIN tạo lịch với 6 trường. Thử cron sai, FT sai, phút bằng 0 và 525601, sửa với version cũ | Lỗi trường 422, phiên bản cũ 409. L01 có tên FT, thời lượng và mốc tiếp. CD không sửa lịch |
| E20 | Tắt lịch hợp lệ, L04 với cùng UUID hai lần. Thử riêng FT thiếu token và FT bị khóa sau khi lưu | Một WO cho mỗi ý định. FT thiếu token vẫn WAITING_FT v2. FT khóa thì WAITING_CD v1, giữ hạn, không push. L04 không dời mốc |
| E21 | Chờ lần tự chạy thật và kiểm tra riêng chạy bù hai worker. Cho FT trả rồi CD giao lại | scheduledAt đúng mốc, hạn từ giờ sinh thực tế. Một WO mỗi mốc, một lần chạy bù. Giao lại vẫn giữ hạn |
| E22 | Bấm từng số D01, đối chiếu T02 trên dữ liệu ổn định, gồm giờ đúng hạn và không hạn | Lọc đúng, tổng cdQueue bằng hai hàng chờ. Hai trạng thái cuối, bằng hạn hoặc không hạn không tính quá hạn |
| E23 | A09 của A từ chối, B nhận hai lượt, thử lại với C nhận lượt sau, mở từng WO rồi Back | A có lý do. Mẫu giờ mục 3.1 của 04 cho B 1.020 giây, 1 lần bị trả. Đổi sang C thì B 600 giây, C 420 giây và C không chịu lần bị trả |
| E24 | Lọc A09 từ đầu ngày đến cuối ngày, lượt sau ngoài khoảng. Thử page size 1, FT ngừng hoạt động qua ID, ngày sai, gọi bằng FT | Nhóm trước phân trang, giữ kết quả sau khoảng cho lượt đã giao. CD và ADMIN tra được FT cũ. Sai ngày 400, đảo khoảng 422, FT gọi 403 |
| E25 | Giữ form qua hai lần polling, bên khác ghi. Trên WO riêng gửi N01 thêm alarm sau PUT trước T10, sau đó T10 với version cũ | 409 VERSION_CONFLICT, nháp không mất khi còn quyền cùng lượt. T03, xác nhận lại, xin URL mới, PUT lại, chỉ một S08 và một evidence |
| E26 | Thử restart, đổi tài khoản khi logout offline rồi kết nối, xoay token, từ chối và cấp lại quyền. Thử A05 sai kiểu và thiếu registrationSeq | Mốc lưu vượt qua restart. Không cấp số mới cho lệnh cũ. Chưa xác minh gỡ máy phải báo rõ. Quyền bị từ chối vẫn làm việc. Chuỗi số trả 400, thiếu hoặc số 0 trả 422 |
| E27 | Hai máy thật, thử A08 riêng từng máy. Giao A, giao B, trả lại B, duyệt B | So A và B cạnh nhau với log. TEST không mở WO. Mỗi sự kiện nghiệp vụ chỉ đúng máy khi mỗi FT có một máy |
| E28 | Mở push lúc foreground, background, khởi động nguội, sau đổi tài khoản | Mỗi lần chạm hợp lệ dẫn đúng T03 một lần. Không điều hướng trùng, không mở bản cache của người trước |
| E29 | Cho A đăng nhập cả hai máy, giao A, sau đó gỡ máy thứ hai, giao WO mới và khôi phục B | Ban đầu cả hai máy A nhận. Sau gỡ chỉ máy A còn active nhận. Khôi phục hai FT riêng trước tổng duyệt |
| E30 | Hai Android cùng Wi-Fi. A và B nộp ảnh khác nhau trên hai WO, web mở link. Đo giờ gửi và nhận trên cả hai máy | Truy cập được host đã ký. Không lẫn ảnh. Ghi độ trễ và đối chiếu người nhận từng sự kiện |
| E31 | Chạy file 11 lần một với hai máy và FCM | Đúng 12 event WO chính, 3 lượt, 2 lần nộp, bốn ý định gửi nghiệp vụ cho WO chính và đủ 3 nguồn |
| E32 | Chạy lần hai với ID và khóa mới. Kiểm tra lại dữ liệu lần một, phát lại ID cũ | Lượt độc lập. Lần cũ giữ nguyên sau khi thử lại, cả hai lượt có bằng chứng |

**E25 · Cách tái hiện trên BE thử** — Chụp V sau T06. T09 và PUT không tăng version. Một externalAlarmId mới cùng ticket tăng version lên V+1. T10 cũ bị chặn, T10 đã xác nhận lại thành công ở V+2. Nếu FT đã mất quyền thì trả 404 và xóa nháp. Không thêm alarm vào WO chính của kịch bản 12 event.

## 3. Nghiệm thu theo tầng

1. **Fixture** — Kiểm tra kiểu, giao diện và lỗi với dữ liệu mẫu. Không tính là đã ghép.
2. **HTTP + MOCK** — E01–E25 chạy tích hợp đúng lớp, dùng fixture BE cô lập cho lỗi cần tiêm. E26 chạy phần đổi phiên có thể kiểm được. Dùng log cho đích gửi. Ghi riêng ca mới chỉ mô phỏng. Không dùng Postman để kết luận hành vi giao diện hoặc ảnh thật trên Android.
3. **Thiết bị** — Hoàn tất E26–E32 với hai máy Android và FCM, kiểm tra lại các ca trước sau đổi cấu hình. Dữ liệu giờ cố định E23 chạy bằng fixture riêng. Không ép thao tác thật phải có đúng 1.020 giây. Với mục tiêu “vài giây”, đề xuất đo từ lúc server ghi thành công đến lúc máy hiển thị, ghi độ trễ thực và cờ vượt 5 giây để rà soát. Ngưỡng này chưa phải cam kết dịch vụ.
4. **Kết luận** — Thiếu điều kiện ghi BLOCKED. Sai người, lộ dữ liệu, mất bằng chứng, tự đóng hoặc tạo trùng thì dừng nghiệm thu phần đó, lưu ca tái hiện và chạy lại sau sửa. Báo số PASS, FAIL, BLOCKED, NOT_RUN theo từng mode. Chưa đủ hai lượt thật thì báo mức đã đạt.

```text
Mã ca / runId / revision / mode / thiết bị / người chạy
Tiền điều kiện / ID WO / version / lượt / giờ bắt đầu
Thao tác / kỳ vọng / kết quả thực / traceId đã lọc
Máy đích / máy đối chứng / thời gian nhận / bằng chứng đã che
Kết luận / lỗi / người xử lý / lần chạy lại
```

---

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
