# Đặc tả demo: Hệ thống giao việc và xử lý cảnh báo

17/12/2026 · Phụ trách: ning

## Tổng quan và phạm vi demo

Demo tuần sau cần cho thấy một ticket đi trọn vòng đời. Ticket sinh ra từ một trong 3 nguồn, được đẩy xuống điện thoại của đúng người được giao. Người đó gửi mô tả hoặc ảnh để đóng việc, rồi hệ thống xác nhận kết thúc. Web quản trị theo dõi được toàn bộ quá trình.

Phạm vi demo gồm 3 mục đầu của ghi chú họp:

1. **Đầu vào:** 3 nguồn việc là cảnh báo trực tiếp, công việc định kỳ và công việc do người giao.
2. **Đầu ra:** gửi thông báo xuống app mobile của nhân viên được giao, theo tài khoản riêng và vào thiết bị cụ thể. Nhân viên xử lý xong thì nhập mô tả hoặc chụp ảnh, rồi bấm đóng việc (bước Hoàn thành trong sơ đồ WO); WO chỉ kết thúc sau bước xác nhận.
3. **Xác nhận:** hệ thống kiểm tra việc đã hoàn thành chưa rồi mới kết thúc ticket. Bên xác nhận là người hay AI tùy đầu việc và nguồn cảnh báo, để giai đoạn sau; demo chốt CD xác nhận mọi WO (câu #3).

Demo có 2 giao diện: web quản trị cho người điều phối, app mobile cho nhân viên xử lý.

Đây là bản chốt cho demo. Chỗ nào thông tin chưa rõ, đặc tả làm theo một giả định; danh sách điểm chưa rõ và giả định nằm ở [Các điểm cần làm rõ](cac-diem-can-lam-ro.md).

Chi tiết kỹ thuật theo gói WO Demo v3.1.1 của Nam ngày 18/12/2026, nằm trong `docs/WO-Demo-v3.1.1-Nam-Ning/`. API Contract v1.1.1 (file 04) có đủ 26 thao tác, mẫu JSON và mã lỗi; file 05 là ma trận trạng thái. Hợp đồng còn là bản dự thảo cho tới khi hai bên phản hồi các mục C01–C09. Đặc tả này giữ ở mức nghiệp vụ; về tên trường, mã lỗi và giới hạn kỹ thuật thì theo hợp đồng.

**Demo đạt khi:**

- [ ] Nhận được WO từ hệ thống nguồn (hoặc màn hình mô phỏng), từ lịch định kỳ và do CD tạo tay; mỗi WO có mã riêng
- [ ] CD tiếp nhận và giao FT trên web; điện thoại của FT được giao nhận thông báo đẩy, máy của FT khác không nhận. Kiểm trên 2 máy Android thật; kết quả chạy giả lập (MOCK) báo riêng
- [ ] FT tiếp nhận hoặc từ chối, tạm dừng và tiếp tục, rồi nộp mô tả hoặc ảnh thật
- [ ] CD phê duyệt đóng hoặc không duyệt; web và app cập nhật trạng thái theo đó
- [ ] Web hiển thị lịch sử từng bước của WO (ai làm, lúc nào, lý do) và lịch sử làm việc của từng FT

## Vai trò người dùng

Demo dùng 3 vai trò người dùng và 2 bên tự động, theo các làn của sơ đồ WO. Phân quyền chi tiết để giai đoạn sau.

| Vai trò | Dùng giao diện | Làm được gì trong demo |
| --- | --- | --- |
| Quản trị viên | Web | Quản lý tài khoản và thiết bị, cấu hình việc định kỳ, xem toàn bộ WO và lịch sử làm việc FT |
| CD (điều phối) | Web | Tạo WO tay, tiếp nhận hoặc từ chối WO, giao FT, phê duyệt đóng hoặc không duyệt |
| FT (nhân viên hiện trường) | App mobile | Nhận thông báo, tiếp nhận hoặc từ chối, tạm dừng và tiếp tục, hoàn thành kèm mô tả hoặc ảnh |
| Hệ thống nguồn (GNOC, NOCPRO, QLCTKT...) | Không có giao diện | Gửi cảnh báo vào hệ thống (giả định, câu #23); demo dùng màn hình mô phỏng thay thế |
| Hệ thống nội bộ (quy tắc hoặc AI) | Không có giao diện | Sinh WO định kỳ và giao thẳng FT cài sẵn, gửi thông báo |

Mỗi FT có tài khoản riêng. Một tài khoản có thể có nhiều thiết bị, và thông báo chỉ gửi tới các thiết bị đang hoạt động của FT được giao. Người khác đăng nhập trên cùng máy thì máy chuyển sang người đó. Mỗi lần đăng ký, app gửi kèm số thứ tự tăng dần theo bản cài (`registrationSeq`), nên một yêu cầu đăng ký cũ đến muộn không giành lại được máy. Đăng xuất gỡ đúng liên kết của phiên đó (`bindingId`), rồi máy ngưng nhận thông báo.

## Luồng nghiệp vụ

Mọi việc là một WO (Work Order, phiếu công việc) và đi qua 3 bên: hệ thống nguồn tạo WO, CD (điều phối) tiếp nhận và giao việc, FT (nhân viên hiện trường) thực hiện. WO chỉ đóng khi CD phê duyệt. FT từ chối thì WO quay về CD; CD không duyệt thì WO được giao lại cho FT. Trong tài liệu này, ticket và WO là một.

Sơ đồ luồng WO hiện tại của dự án:

![Sơ đồ luồng WO](images/luong-wo.png)

**Các bước theo sơ đồ:**

| Bước | Bên làm | Làm trên | Kết quả |
| --- | --- | --- | --- |
| 1. Tạo WO | Hệ thống nguồn (GNOC, NOCPRO, QLCTKT...) hoặc CD tạo tay | API nhận cảnh báo (POST /alarms), hoặc web | WO ở Chờ CD; riêng WO định kỳ vào thẳng Chờ FT nhận của FT cài sẵn |
| 2. Quyết định thực hiện | CD | Web | Không: từ chối WO, kết thúc. Có: sang bước 3 |
| 3. Tiếp nhận và giao cho FT | CD | Web | WO ở Chờ FT nhận; điện thoại FT nhận thông báo đẩy |
| 4. Quyết định thực hiện | FT | App | Không: từ chối kèm lý do, WO quay về bước 2. Có: tiếp nhận |
| 5. Thực hiện | FT | App | Đang thực hiện; có thể Tạm dừng rồi Tiếp tục |
| 6. Hoàn thành | FT | App | Bấm đóng việc kèm mô tả hoặc ảnh; WO ở Chờ phê duyệt |
| 7. Phê duyệt đóng | CD | Web | OK: WO đóng. Không OK: quay lại bước 3, giao lại cho FT |

Ba nguồn việc trong ghi chú họp đi vào bước 1 như sau. Cảnh báo trực tiếp: hệ thống nguồn gửi bản tin có mã ticket và mã cảnh báo bên nguồn, hệ thống mình tạo WO (giả định, câu #23, mục C01 của hợp đồng). Công việc định kỳ: bộ lập lịch tạo WO và giao thẳng cho FT cài sẵn trong lịch, vì chưa có quy tắc chia ca (câu #9). Việc do người giao: WO CD tạo tay (điểm bắt đầu trong làn CD).

**Quy ước dùng cho demo:**

- CD tiếp nhận rồi giao cho FT, theo sơ đồ WO (câu #1); trên web là một thao tác Tiếp nhận và giao FT.
- Đóng việc (Hoàn thành) phải có mô tả hoặc ít nhất 1 ảnh, theo ghi chú họp. Tối đa 5 ảnh JPEG hoặc PNG, mỗi ảnh tối đa 5 MiB và 20 triệu pixel; app tự thu nhỏ ảnh lớn hơn.
- CD xác nhận (phê duyệt đóng) mọi WO (câu #3, C02); về lâu dài bên xác nhận là người hay AI chưa chốt.
- Từ chối (cả CD và FT), tạm dừng và không duyệt đều bắt buộc lý do, từ 1 đến 500 ký tự. Tạm dừng không giới hạn thời gian.
- FT từ chối thì WO về Chờ CD và FT đó mất quyền xem WO; CD giao lại hoặc từ chối luôn.
- CD không duyệt thì giao lại ngay trong cùng thao tác. Mặc định là FT cũ, CD được chọn FT khác (câu #7).
- Mỗi lần giao là một lượt mới. FT phải bấm Tiếp nhận lại rồi mới nộp bằng chứng mới, kể cả khi được giao lại đúng người cũ.
- WO định kỳ giao thẳng cho FT cài sẵn trong lịch, không qua hàng chờ CD (câu #9, C04). FT chỉ thiếu token vẫn được giao. FT bị khóa sau khi lưu lịch thì WO về Chờ CD, giữ hạn và không gửi thông báo. FT từ chối thì WO về Chờ CD như WO khác.
- Chưa có nhắc lại hay chuyển cấp khi FT hoặc CD chậm phản hồi, vì việc này cần con người xác nhận (câu #5).
- Không báo trạng thái ngược về hệ thống nguồn; WO lưu sẵn mã ticket bên nguồn để làm sau (câu #11).
- CD tạo WO tay mà chọn FT ngay: backend tạo WO ở Chờ CD rồi chuyển ngay sang Chờ FT nhận trong cùng thao tác, ghi 2 dòng lịch sử (Tạo WO, Giao FT) và gửi thông báo.
- Hạn xử lý do cấp trên cài cho từng WO (câu #24, #28); demo để CD cài thay (C03). WO tạo tay luôn có hạn. WO từ cảnh báo chưa có hạn cho tới lần giao đầu, lúc đó CD bắt buộc nhập. WO đã có hạn thì giữ nguyên hạn khi giao lại. WO định kỳ có hạn bằng giờ tạo thực tế cộng số phút cài trong lịch.
- Hạn nhập vào phải sau giờ hiện tại. WO chưa có hạn hiển thị “Chưa có hạn”, xếp cuối khi sắp theo hạn và không tính vào WO quá hạn.
- Tạm dừng, từ chối và làm lại không làm đổi hạn xử lý (câu #25).
- Mỗi cặp hệ thống nguồn và mã ticket bên nguồn chỉ có một WO suốt vòng đời (giả định, câu #29, C01). Cảnh báo mới cùng ticket khi WO chưa kết thúc được gắn vào WO, kể cả đang Chờ phê duyệt, và nâng mức ưu tiên nếu nặng hơn. Việc này không đổi trạng thái, không đổi lượt giao và không gửi thêm thông báo.
- Gửi lặp cùng cảnh báo, hoặc gửi sau khi WO đã đóng hay bị từ chối, chỉ trả lại WO cũ. Hai ticket khác mã luôn là hai WO, kể cả cùng trạm.
- Hai người cùng thao tác trên một WO thì thao tác đến sau bị từ chối và phải tải lại (kiểm tra phiên bản WO, C07). Bấm lặp Tạo WO tay hoặc Chạy ngay do mất mạng không sinh thêm WO.

## Vòng đời ticket

WO có 7 trạng thái, khớp với sơ đồ luồng WO. FT chỉ đưa WO tới Chờ phê duyệt; bước sang Đã đóng luôn do CD quyết định.

![Vòng đời WO, 7 trạng thái](images/vong-doi-wo.png)

FT từ chối đưa WO về lại Chờ CD, để CD quyết định lại. CD không duyệt đưa WO về Chờ FT nhận, và FT được giao phải tiếp nhận lại. Mọi chuyển trạng thái ngoài sơ đồ đều bị backend từ chối. Mỗi lần từ chối, tạm dừng hay không duyệt đều ghi lý do vào lịch sử.

Bảng mã trạng thái dùng chung cho backend, web và app (bộ mã do team kỹ thuật đề xuất):

| Mã | Tên hiển thị | Khi nào |
| --- | --- | --- |
| `WAITING_CD` | Chờ CD | WO mới từ cảnh báo, WO tạo tay chưa chọn FT, hoặc FT từ chối trả về |
| `WAITING_FT` | Chờ FT nhận | CD đã giao, CD không duyệt và giao lại, hoặc WO định kỳ vừa sinh |
| `IN_PROGRESS` | Đang thực hiện | FT đã tiếp nhận hoặc tiếp tục |
| `PAUSED` | Tạm dừng | FT tạm dừng kèm lý do |
| `PENDING_APPROVAL` | Chờ phê duyệt | FT đã hoàn thành kèm mô tả hoặc ảnh |
| `CLOSED` | Đã đóng | CD phê duyệt; kết thúc |
| `REJECTED_BY_CD` | Đã từ chối | CD từ chối; kết thúc |

Bảng chuyển trạng thái; mọi chuyển khác bị backend từ chối:

| Trạng thái hiện tại | Hành động | Ai | API | Trạng thái mới | Thông báo |
| --- | --- | --- | --- | --- | --- |
| `WAITING_CD` | Tiếp nhận và giao FT | CD | T04 `POST /tickets/{id}/assign` | `WAITING_FT` | ASSIGNED tới FT |
| `WAITING_CD` | Từ chối WO (bắt buộc lý do) | CD | T05 `POST /tickets/{id}/reject` | `REJECTED_BY_CD` | — |
| `WAITING_FT` | Tiếp nhận | FT | T06 `POST /tickets/{id}/accept` | `IN_PROGRESS` | — |
| `WAITING_FT` | Từ chối (bắt buộc lý do) | FT | T05 `POST /tickets/{id}/reject` | `WAITING_CD` | — |
| `IN_PROGRESS` | Tạm dừng (bắt buộc lý do) | FT | T07 `POST /tickets/{id}/pause` | `PAUSED` | — |
| `PAUSED` | Tiếp tục | FT | T08 `POST /tickets/{id}/resume` | `IN_PROGRESS` | — |
| `IN_PROGRESS` | Hoàn thành (mô tả hoặc ảnh) | FT | T10 `POST /tickets/{id}/complete` | `PENDING_APPROVAL` | — |
| `PENDING_APPROVAL` | Phê duyệt đóng (`ok`) | CD | T11 `POST /tickets/{id}/approve` | `CLOSED` | CLOSED tới FT |
| `PENDING_APPROVAL` | Không duyệt (`not_ok`, bắt buộc lý do và FT) | CD | T11 `POST /tickets/{id}/approve` | `WAITING_FT` | REASSIGNED tới FT |

Mỗi lệnh đổi trạng thái gửi kèm phiên bản WO người dùng đang xem (`expectedVersion`). Phiên bản đã cũ thì backend trả 409 `VERSION_CONFLICT`; đúng phiên bản nhưng sai trạng thái thì trả 409 `INVALID_STATE`. Người dùng tải lại rồi quyết định, app và web không tự gửi lại.

Trong demo, CD phê duyệt đóng mọi WO, bất kể nguồn (câu #3). Ticket có sẵn 3 cột để trống cho giai đoạn sau: `approver_type` (CD, AI hoặc SYSTEM; demo luôn là CD), `ai_confidence` và `ai_note`.

AI (API LLM ViettelAI) quyết định ở những bước nào chưa được chốt (câu #22). Ba cột trên giúp nối AI sau này mà không phải đổi bảng hay API của web và app.

## Mô hình dữ liệu tối thiểu

Demo cần 7 bảng. Cả 3 nguồn việc đều đổ về cùng một bảng Ticket, phân biệt bằng trường `source`.

| Bảng | Trường chính | Ghi chú |
| --- | --- | --- |
| User | id (số), tên đăng nhập, họ tên, vai trò, số điện thoại, đang hoạt động | Vai trò: ADMIN, CD, FT. API không trả mật khẩu |
| Device | id (số), user\_id, device\_id (chuỗi định danh bản cài), device\_name, nền tảng, push\_token, is\_active, lần cuối online, binding\_id, registration\_seq lớn nhất đã nhận | Thông báo gửi tới thiết bị `is_active = 1`. Đăng ký với số thứ tự không lớn hơn số đã nhận bị từ chối. Đăng xuất gỡ đúng binding\_id; FCM báo token hỏng thì `is_active = 0` |
| Alarm | id, ticket\_id, mã cảnh báo bên nguồn, mã loại cảnh báo, đối tượng (trạm, tủ, thiết bị), mức độ (CRITICAL, MAJOR, MINOR, WARNING), dữ liệu gốc, thời điểm nhận | Cảnh báo cùng ticket gắn vào WO theo quy ước ở mục Luồng nghiệp vụ. API không trả dữ liệu gốc |
| Schedule | id, tên việc, biểu thức cron 6 trường theo giờ Việt Nam, mức ưu tiên, FT nhận, số phút xử lý, bật/tắt, lần chạy tới, version | Bộ lập lịch đọc bảng này để sinh WO định kỳ và giao thẳng cho FT nhận. Sửa lịch không sửa các WO đã sinh |
| Ticket (WO) | id (số), mã WO hiển thị (ví dụ WO-000101), source, hệ thống nguồn, mã ticket bên nguồn, schedule\_id, scheduled\_at, tiêu đề, mô tả, đối tượng, mức ưu tiên, CD phụ trách, FT được giao, trạng thái, hạn xử lý, version, lượt giao, lý do làm lại gần nhất, approver\_type, ai\_confidence, ai\_note (để trống trong demo), thời điểm tạo và đóng | source: ALARM, SCHEDULED, MANUAL; trạng thái: 7 mã ở mục Vòng đời. Cặp hệ thống nguồn và mã ticket bên nguồn là duy nhất. version tăng mỗi lần đổi trạng thái hoặc thêm cảnh báo. scheduled\_at để trống khi Chạy ngay |
| Evidence | id, ticket\_id, lượt giao, FT nộp, mô tả, danh sách object key của ảnh trên MinIO, thời điểm nộp, lý do không duyệt và thời điểm trả của lượt đó | Mỗi lần hoàn thành là một bản ghi của lượt hiện tại, không sửa lượt cũ. CD và ADMIN xem mọi lượt; FT chỉ xem các lượt do mình nộp (C06) |
| TicketEvent | id, ticket\_id, loại tác nhân (CD, FT, SYSTEM, SOURCE), người thao tác, FT liên quan, hành động, trạng thái trước, trạng thái sau, lượt giao, version WO, lý do, thời điểm | Hành động: CREATED, ASSIGNED, CD\_REJECTED, FT\_REJECTED, ACCEPTED, PAUSED, RESUMED, COMPLETED, REASSIGNED, APPROVED. Từ đây truy ra lịch sử làm việc của từng FT (bắt buộc, câu #21) |

Mức ưu tiên dùng 4 bậc P1 đến P4. WO từ cảnh báo lấy mức ưu tiên theo bảng quy đổi tạm: CRITICAL (nghiêm trọng) P1, MAJOR (cao) P2, MINOR (trung bình) P3, WARNING (thấp) P4 (câu #13); việc giao tay do người giao chọn. ID nội bộ là số; mã ticket, mã cảnh báo bên nguồn và device\_id là chuỗi, giữ nguyên số 0 ở đầu.

## Màn hình web quản trị

Web cần 9 màn hình. Màn hình Mô phỏng hệ thống nguồn giúp demo chạy được khi chưa nối với hệ thống cảnh báo thật.

| Màn hình | Hiển thị | Thao tác |
| --- | --- | --- |
| Đăng nhập | Ô tài khoản, mật khẩu | ADMIN vào Dashboard, CD vào danh sách lọc sẵn Chờ CD. Tài khoản FT được hướng dẫn dùng app |
| Dashboard | Tổng số WO; số WO theo 7 trạng thái, 4 mức ưu tiên, 3 nguồn; WO quá hạn; hàng chờ của CD (Chờ CD và Chờ phê duyệt) | Bấm vào số để mở danh sách đã lọc |
| Danh sách WO | Bảng WO: mã, tiêu đề, nguồn, ưu tiên, FT được giao, trạng thái, hạn (WO chưa có hạn hiện “Chưa có hạn”) | Lọc theo trạng thái, nguồn, ưu tiên, FT, quá hạn; tìm theo mã WO; sắp theo ưu tiên hoặc giờ tạo; phân trang |
| Chi tiết WO | Thông tin WO, mã ticket bên nguồn, lượt giao và các cảnh báo gắn vào. Mọi lượt bằng chứng (mô tả, ảnh), lượt mới nhất ở trên, mỗi lượt kèm lý do không duyệt của chính nó. Lịch sử từng bước kèm lý do | Chỉ CD thao tác, ADMIN chỉ xem. Theo trạng thái: Tiếp nhận và giao FT (bắt buộc nhập hạn nếu WO chưa có), Từ chối WO (bắt buộc lý do), Phê duyệt đóng, Không duyệt (bắt buộc lý do, chọn lại FT, mặc định FT cũ) |
| Tạo WO tay | Form: tiêu đề, mô tả, đối tượng, ưu tiên, hạn (bắt buộc, sau giờ hiện tại); có thể chọn FT ngay | Tạo; nếu đã chọn FT thì WO vào thẳng Chờ FT nhận và gửi thông báo ngay |
| Việc định kỳ (ADMIN) | Danh sách lịch: tên, ưu tiên, FT nhận, số phút xử lý, lịch chạy (cron, giờ Việt Nam) và lần chạy tới; lịch tắt ghi “Đã tắt” | Thêm, sửa, bật/tắt, Chạy ngay. Chạy ngay dùng được cả khi lịch tắt và không đổi lần chạy tới |
| Nhân viên và thiết bị (ADMIN) | Danh sách CD, FT; thiết bị của từng người: tên máy, đang hoạt động hay không, có push token hay không, lần cuối online | Thêm CD hoặc FT, gỡ thiết bị, gửi thông báo thử; mở Lịch sử làm việc của một FT. Không có sửa quyền, khóa hay xóa người |
| Lịch sử làm việc FT (ADMIN, CD) | Mỗi WO FT được giao trong khoảng ngày là một dòng: mã, tiêu đề, lúc được giao, lúc tiếp nhận, lúc hoàn thành, lúc đóng, thời gian xử lý, số lần bị không duyệt, trạng thái hiện tại, lý do từ chối nếu có. Mở rộng một dòng để xem từng lượt | Chọn FT, lọc theo ngày giao (mặc định từ đầu tháng đến hôm nay); bấm mã để mở Chi tiết WO |
| Mô phỏng hệ thống nguồn | Form: hệ thống nguồn, mã cảnh báo, đối tượng, mức độ, tiêu đề. Mục nâng cao hiện mã ticket và mã cảnh báo bên nguồn, tự sinh | Gửi sự cố mới, gửi thêm cảnh báo vào cùng ticket hoặc gửi lại (gọi `POST /alarms`); mở WO vừa tạo hoặc vừa cập nhật |

Thời gian xử lý trong Lịch sử làm việc FT cộng các lượt đã nộp, từ lúc tiếp nhận đến lúc hoàn thành, gồm cả lúc tạm dừng và không tính thời gian chờ CD. Lần không duyệt tính cho người đã nộp lượt đó, kể cả khi CD giao lại cho người khác (C05).

Danh sách và chi tiết WO đang mở tự làm mới mỗi 5 giây để người xem thấy trạng thái đổi khi nhân viên thao tác trên app. Việc làm mới chỉ cập nhật dữ liệu đang hiển thị: không đóng hộp thoại, không xóa nội dung đang nhập. Nếu WO đổi trong lúc hộp thoại đang mở, web báo có dữ liệu mới và yêu cầu tải lại trước khi gửi. Web dừng hỏi khi tab bị ẩn hoặc hết phiên.

## Màn hình app mobile nhân viên

App cần 5 màn hình, xoay quanh một việc: nhận thông báo và đóng việc có bằng chứng.

| Màn hình | Hiển thị | Thao tác |
| --- | --- | --- |
| Đăng nhập | Ô tài khoản, mật khẩu | Chỉ FT đăng nhập được. Đăng nhập xong thì tự đăng ký thiết bị (device\_id, tên máy, push\_token, số thứ tự đăng ký). Chưa cấp quyền thông báo vẫn dùng được app nhưng không nhận thông báo |
| Việc của tôi | Đầu trang là các ô số đếm: Chờ nhận, Đang thực hiện, Quá hạn, Sắp tới hạn (câu #30). Dưới là các tab Chờ nhận, Đang thực hiện (gồm Tạm dừng), Chờ phê duyệt, Đã đóng. Mỗi thẻ: mã WO, tiêu đề, ưu tiên có màu, trạng thái, hạn (quá hạn tô đỏ), nguồn, nhãn “Bị trả lại” khi đang làm lại. Nút cài đặt mở thông tin tài khoản, tên máy, cảnh báo khi chưa cấp quyền thông báo và nút Đăng xuất | Bấm ô để mở danh sách đã lọc; kéo để làm mới, tải thêm, mở chi tiết |
| Chi tiết việc | Tiêu đề, mã, nguồn, đối tượng, mô tả, ưu tiên, hạn, lượt giao; lý do không duyệt khi đang làm lại; các lần chính FT này đã gửi bằng chứng, lần mới nhất ở trên | Theo trạng thái: Tiếp nhận, Từ chối (bắt buộc lý do), Tạm dừng (bắt buộc lý do), Tiếp tục, Hoàn thành. Chờ phê duyệt và Đã đóng chỉ xem |
| Hoàn thành | Ô mô tả, ảnh đã chọn, tiến độ tải từng ảnh | Chụp hoặc chọn tối đa 5 ảnh; app thu nhỏ ảnh quá 20 triệu pixel, xin link tải lên, đẩy ảnh lên MinIO rồi mới gửi hoàn thành. Phải có mô tả hoặc ít nhất 1 ảnh. Ảnh lỗi thì cho thử lại hoặc để FT tự bỏ, app không tự bỏ |
| Thông báo đẩy | Mã WO, tiêu đề và mức ưu tiên trên màn hình khóa | Bấm vào mở thẳng chi tiết WO đó. App đang mở thì hiện banner và làm mới danh sách. WO không còn được giao thì báo “Việc không còn được giao cho bạn” |

App nhận thông báo trong 3 trường hợp: được giao WO (ASSIGNED), WO bị CD không duyệt và giao lại (REASSIGNED), WO đã được phê duyệt đóng (CLOSED). Thông báo thử của quản trị viên (TEST) chỉ báo thử, không mở WO. App viết bằng React Native. Các ô Chờ nhận, Đang thực hiện và Quá hạn đếm bằng bộ lọc sẵn có của `GET /tickets`. Ô Sắp tới hạn cần thêm bộ lọc vào hợp đồng và chờ chốt ngưỡng (câu #30).

## API và thông báo đẩy

Một backend chung phục vụ cả web và app, gồm 26 thao tác REST theo API Contract v1.1.1 và 1 bộ lập lịch chạy nền. Bảng dưới chỉ tóm tắt; mẫu JSON, giới hạn từng trường và mã lỗi đầy đủ nằm trong hợp đồng.

| Mã | Endpoint | Ai gọi | Việc làm |
| --- | --- | --- | --- |
| A01 | `POST /auth/login` | Web, app | Đăng nhập, trả JWT hạn 8 giờ; demo không có làm mới token |
| A02 | `POST /auth/logout` | Web, app | Đăng xuất; app gửi device\_id và binding\_id để gỡ đúng máy |
| A03 | `GET /users` | ADMIN, CD | Danh sách người dùng; CD chỉ thấy FT đang hoạt động |
| A04 | `POST /users` | ADMIN | Thêm CD hoặc FT |
| A05 | `POST /devices` | App | Đăng ký thiết bị kèm số thứ tự đăng ký; số cũ trả 409 |
| A06 | `GET /users/{id}/devices` | ADMIN | Thiết bị của một người, không trả token |
| A07 | `DELETE /devices/{id}` | ADMIN | Gỡ thiết bị |
| A08 | `POST /devices/{id}/test-push` | ADMIN | Gửi thông báo thử tới một thiết bị |
| A09 | `GET /users/{id}/history` | ADMIN, CD | Lịch sử làm việc của một FT theo khoảng ngày giao |
| T01 | `POST /tickets` | CD | Tạo WO tay; có FT thì giao luôn |
| T02 | `GET /tickets` | Web, app | Danh sách có lọc và phân trang; FT chỉ nhận WO của mình |
| T03 | `GET /tickets/{id}` | Web, app | Chi tiết kèm cảnh báo, bằng chứng và lịch sử theo quyền; link đọc ảnh tạm tối đa 10 phút |
| T04 | `POST /tickets/{id}/assign` | CD | Tiếp nhận và giao FT, kèm hạn nếu WO chưa có |
| T05 | `POST /tickets/{id}/reject` | CD, FT | CD từ chối WO hoặc FT trả việc |
| T06 | `POST /tickets/{id}/accept` | FT | Tiếp nhận |
| T07 | `POST /tickets/{id}/pause` | FT | Tạm dừng |
| T08 | `POST /tickets/{id}/resume` | FT | Tiếp tục |
| T09 | `POST /tickets/{id}/evidence-upload-urls` | FT | Xin 1 đến 5 link tải ảnh lên MinIO, hạn tối đa 10 phút |
| T10 | `POST /tickets/{id}/complete` | FT | Gửi mô tả và key ảnh sau khi ảnh đã lên MinIO |
| T11 | `POST /tickets/{id}/approve` | CD | Phê duyệt đóng (`ok`) hoặc không duyệt kèm lý do và FT (`not_ok`) |
| N01 | `POST /alarms` | Hệ thống nguồn, màn hình mô phỏng | Nhận cảnh báo, tạo WO mới hoặc gắn vào WO của cùng ticket |
| D01 | `GET /dashboard/summary` | ADMIN, CD | Số liệu cho Dashboard |
| L01 | `GET /schedules` | ADMIN | Danh sách lịch |
| L02 | `POST /schedules` | ADMIN | Tạo lịch |
| L03 | `PATCH /schedules/{id}` | ADMIN | Sửa, bật hoặc tắt lịch |
| L04 | `POST /schedules/{id}/run-now` | ADMIN | Chạy ngay |

T01 và L04 cần header `Idempotency-Key` để bấm lặp không sinh thêm WO. T04 đến T11 và L03 gửi kèm phiên bản đang xem.

Mọi thay đổi trạng thái đều đi qua một hàm duy nhất ở backend. Hàm này kiểm tra chuyển trạng thái có hợp lệ, ghi TicketEvent và gửi thông báo nếu cần. Nhờ vậy web, app và hệ thống tự động không thể làm lệch trạng thái của nhau.

**Lỗi API:** mọi lỗi trả cùng một dạng `{ code, message, fieldErrors[], currentVersion, traceId }`. 400 khi sai cú pháp, sai kiểu hoặc có trường lạ. 401 khi chưa đăng nhập hoặc hết phiên. 403 khi sai vai trò. 404 khi WO không tồn tại hoặc FT không còn được giao WO đó. 409 khi sai phiên bản, sai trạng thái, đăng ký thiết bị cũ hoặc trùng tên đăng nhập. 422 khi thiếu dữ liệu nghiệp vụ: lý do, FT khi không duyệt, hạn, bằng chứng, ảnh không hợp lệ. 503 khi kho ảnh hoặc dịch vụ thông báo tạm lỗi.

**Thông báo đẩy:** dùng Firebase Cloud Messaging (FCM); demo chỉ trên Android, khi làm iOS cần thêm khóa APNs từ tài khoản Apple Developer tải lên Firebase. Thông báo hiện mã WO, tiêu đề và mức ưu tiên. Phần dữ liệu chỉ gồm chuỗi: loại (ASSIGNED, REASSIGNED, CLOSED, TEST), ticketId, eventId, mã WO, ưu tiên; app tự gọi API lấy chi tiết. Server chỉ gửi sau khi đã ghi xong dữ liệu, tới mọi thiết bị đang hoạt động của FT được giao. Kết quả gửi ghi vào log có cấu trúc, chưa lưu bảng riêng (C09). Token bị FCM báo hỏng thì đặt `is_active = 0`. Khi chưa có Firebase, backend chạy chế độ MOCK: chỉ ghi lại đích gửi, không chứng minh máy đã nhận.

**Cập nhật web:** demo dùng hỏi lại server mỗi 5 giây cho đơn giản; khi số người dùng lớn thì đổi sang WebSocket hoặc Server-Sent Events.

## Kế hoạch triển khai và kịch bản demo

Với 5 ngày làm việc, cách an toàn nhất là làm xong luồng một ticket từ đầu đến cuối ngay ngày 2, rồi mới mở rộng ra 3 nguồn và các màn hình phụ. Ngày 5 chỉ dành để chạy thử kịch bản và sửa lỗi.

**Công nghệ:**

| Thành phần | Công nghệ | Phụ trách | Ghi chú |
| --- | --- | --- | --- |
| Backend | Java Spring Boot | Nguyễn Xuân Nam | Đã chốt (câu #14). Đăng nhập bằng JWT, không lưu phiên phía server |
| Cơ sở dữ liệu | Oracle | Nguyễn Xuân Nam | Đã chốt (câu #15). Demo dùng 7 bảng ở mục Mô hình dữ liệu. Cột đúng/sai dùng `NUMBER(1)`; tên bảng tránh trùng từ khóa Oracle (ví dụ `APP_USERS`, `WORK_ORDERS`) |
| Bộ nhớ đệm | Redis | Nguyễn Xuân Nam | Chỉ dùng chống tạo trùng WO: `SETNX` kèm thời hạn để chặn cảnh báo dồn dập trong vài giây. Oracle thêm unique index cho WO chưa kết thúc để chắc chắn không bao giờ trùng. Demo không lưu phiên đăng nhập, không làm hàng đợi trong Redis |
| Web quản trị | React / Next.js | ning | Dashboard và bảng phân việc cho CD |
| App mobile | React Native (Expo development build, TypeScript), demo trên 2 máy Android thật; iOS để sau | ning | Không dùng Expo Go vì không hỗ trợ đủ thông báo đẩy. Dùng chung kiểu dữ liệu và hàm gọi API với web; nhận thông báo qua @react-native-firebase/messaging |
| Thông báo đẩy | Firebase Cloud Messaging | Backend | Gửi từ server bằng Firebase Admin SDK, chạy bất đồng bộ (`@Async`) và ghi kết quả gửi vào log có cấu trúc (C09); demo chưa cần hàng đợi và gửi lại |
| Lưu ảnh | MinIO | Backend | App tải ảnh thẳng lên MinIO qua link tạm do backend cấp. Link phải ký bằng địa chỉ điện thoại truy cập được (IP LAN hoặc domain HTTPS, đặt trong `MINIO_PUBLIC_ENDPOINT`), không ký bằng `localhost`. Bucket bật CORS cho web; web xem ảnh qua link đọc tạm, không mở public bucket |
| AI | API LLM ViettelAI | Chưa giao | Chưa dùng trong demo; các bước AI quyết định chưa chốt (câu #22) |

**Lịch 5 ngày** theo kế hoạch chung v3.1.1 (file 00). Nam báo API nào đã sẵn sàng theo từng mốc; trong lúc chờ, web và app chạy trên dữ liệu mẫu theo hợp đồng.

| Ngày | Nam · Backend | ning · Web và app | Đầu ra để ghép |
| --- | --- | --- | --- |
| 1 | Hợp đồng, dữ liệu mẫu, bắt đầu đăng nhập và thiết bị | Kiểu dữ liệu và client dùng chung, dữ liệu mẫu; khung web và đăng nhập; khung app; build Android thử sớm | Hai giao diện đọc được dữ liệu mẫu của 26 thao tác |
| 2 | Đăng nhập, thiết bị, luồng WO, nộp mô tả | Web: danh sách, tạo tay, chi tiết. App: đăng nhập, đăng ký máy, danh sách, chi tiết, nộp mô tả | Tạo tay → FT tiếp nhận → nộp mô tả → CD duyệt, chạy qua HTTP thật |
| 3 | Ảnh trên MinIO, nhận cảnh báo, lịch sử FT | Web: mô phỏng cảnh báo. App: nộp ảnh | Tải ảnh thật, xem ảnh trên web; cảnh báo vào hàng chờ CD |
| 4 | Lịch tự chạy, dashboard, gửi FCM | Web: việc định kỳ, dashboard, nhân viên và thiết bị, lịch sử FT. App: nhận và mở thông báo; ghép 2 máy | Lịch thật, Chạy ngay, thông báo tới đúng máy |
| 5 | Giữ môi trường ổn định, chạy lại sau khi sửa | Hai lượt tổng duyệt độc lập | Bằng chứng cho 3 nguồn và 2 Android; kết quả MOCK báo riêng |

Nếu trễ thì giữ đường đi của ngày 2, thử ảnh và thiết bị sớm, bớt phần trang trí. Chưa có Firebase hoặc máy thật thì tiếp tục MOCK, không kết luận đã nhận thông báo thật.

**Kịch bản demo** (khoảng 10 phút; 2 phiên web ADMIN và CD; 2 điện thoại Android của FT A và B; theo file 11 của gói v3.1.1):

1. ADMIN mở Dashboard và Nhân viên: mỗi FT có đúng một máy. Gửi thông báo thử tới từng máy, tách khỏi thông báo nghiệp vụ.
2. CD gửi từ màn hình mô phỏng một cảnh báo GNOC, POWER\_FAIL, BTS\_HN\_01, mức MAJOR, mã ticket mới. WO hiện P2, Chờ CD, chưa có hạn.
3. CD giao A và nhập hạn. Điện thoại A nhận thông báo, B không nhận. A chạm thông báo mở đúng WO.
4. A từ chối “Ngoài địa bàn”. WO rời máy A, web cập nhật. CD giao B, giữ hạn cũ; B nhận thông báo.
5. B tiếp nhận, tạm dừng “Chờ cấp điện”, tiếp tục rồi nộp mô tả. Web hiện Chờ phê duyệt.
6. CD không duyệt với lý do “Cần ảnh cầu dao” và chọn lại B. B nhận thông báo và thấy lý do.
7. B tiếp nhận lại, chụp một ảnh và nộp chỉ ảnh. Web hiện ảnh lượt mới phía trên lượt cũ.
8. CD xem ảnh rồi phê duyệt đóng; B nhận thông báo. Chỉ ra lịch sử đúng người, đúng lý do.
9. ADMIN bấm Chạy ngay trên lịch “Kiểm tra nguồn BTS” (FT A, 60 phút, đang tắt). WO giao thẳng A, hạn 60 phút, không cần bấm Giao.
10. CD tạo tay một WO có hạn, không chọn FT. WO nguồn MANUAL nằm ở Chờ CD và chưa gửi thông báo.
11. Mở Lịch sử làm việc của B: WO chính có 2 lượt và 1 lần bị không duyệt. Mở lịch sử của A để thấy lý do từ chối. Đối chiếu Dashboard.

WO chính kết thúc với 12 dòng lịch sử, 3 lượt giao, 2 lần nộp và 4 thông báo nghiệp vụ (A, B, B, B).

## Ngoài phạm vi demo

Các mục sau trong ghi chú họp để giai đoạn sau. Thiết kế demo đã chừa chỗ cho chúng, nên không phải làm lại.

| Mục phát triển sau | Demo đã chuẩn bị gì |
| --- | --- |
| Phân quyền user chi tiết | Trường vai trò (ADMIN, CD, FT) trên User; mọi API đã kiểm tra vai trò |
| Vai trò cấp trên cài hạn xử lý | Demo để CD cài hạn (câu #28) |
| Ưu tiên AI dần cho xử lý và quyết định | Ticket chừa sẵn `approver_type`, `ai_confidence`, `ai_note`; bước AI quyết định chưa chốt (câu #22) |
| Tự phê duyệt khi hệ thống nguồn báo hết cảnh báo | Chưa làm; demo CD phê duyệt mọi WO (câu #3) |
| Đóng ticket ID từ trên giao diện xuống hệ thống nguồn | Ticket lưu mã WO bên nguồn (câu #11) |
| Xác định mức ưu tiên và ảnh hưởng của cảnh báo | Demo dùng bảng quy đổi mức độ sang P1–P4; sau này tính theo đối tượng bị ảnh hưởng |
| Đánh giá nhân viên (tiêu chí, năng suất) và hàm tính KPI | TicketEvent ghi đủ thời điểm giao, tiếp nhận, tạm dừng, hoàn thành, số lần từ chối và không duyệt; đã có màn hình Lịch sử làm việc FT (câu #21) |
| Kiểm tra giờ giao việc, giao theo ca, danh sách trực | Demo: CD giao tay, WO định kỳ giao cho FT cài sẵn; sau này giao theo ca và lịch trực |
| Tự mở rộng module cho bài toán | Chưa có yêu cầu cụ thể (câu #20) |
| App iOS | Demo chỉ Android; FCM và React Native dùng được cho iOS sau này |
| Lưu kết quả gửi thông báo vào cơ sở dữ liệu | Demo ghi log có cấu trúc theo sự kiện và thiết bị đích (C09) |
| Nhắc hạn tự động, WebSocket, thao tác khi mất mạng | Web hỏi lại server mỗi 5 giây; app cần mạng để thao tác |

Câu hỏi còn mở và giả định đang dùng được theo dõi riêng ở [Các điểm cần làm rõ](cac-diem-can-lam-ro.md).
