# WO Demo v3.1.1 · Bản triển khai React dành cho Ning

**18/12/2026 · React web và React Native Android · API Contract v1.1.1**

File này dùng độc lập cho AI phía client. Thay các bản cũ trước khi ghép. A05 cần registrationSeq dạng số và có thêm lỗi 409 STALE_DEVICE_REGISTRATION. Mỗi ảnh tối đa 5 MiB và 20.000.000 pixel. Dùng đúng kiểu định danh ở mục 1 của API.

**Bắt đầu nhanh** — Một AI dùng prompt 1 chương 12. Nhiều AI giao phần chung trước, sau đó dùng hai prompt riêng ở mục 2. Giữ số chương theo bộ chung. Chương 03 và 06 là nội bộ BE, chỉ có trong bộ chung. Phụ lục 04 cuối file là hợp đồng mới. Nếu trình xem không hỗ trợ liên kết nội bộ, tìm số chương hoặc W01, M01, E01.

- [00 · Bắt đầu và mốc 5 ngày](#wo-0)
- [12 · Prompt cho AI của Ning](#wo-12)
- [01 · Phạm vi, điểm giữ và sửa](#wo-1)
- [02 · TypeScript dùng chung và bảng 26 API](#wo-2)
- [07 · React web · 9 màn hình](#wo-7)
- [08 · React Native · 5 phần Android](#wo-8)
- [05 · Ma trận 7 trạng thái](#wo-5)
- [10 · Cấu hình máy, LAN, Firebase](#wo-10)
- [09 · 32 ca thử chung](#wo-9)
- [11 · Kịch bản và 12 sự kiện mẫu](#wo-11)
- [04 · API Contract v1.1.1 nguyên văn](#wo-4)

---

<a id="wo-0"></a>

# WO Demo v3.1.1 · Kế hoạch triển khai chung của Nam và Ning

**18/12/2026 · Bản bàn giao để triển khai theo API Contract v1.1.1.** Mục tiêu của buổi demo là nhìn thấy một WO đi từ web tới đúng điện thoại, qua một lần bị trả, có bằng chứng mới và được CD duyệt. Sau đó mở lịch sử nhân viên để chứng minh ai làm lượt nào.

**Ning bắt đầu tại đây** — Đọc [phạm vi và khác biệt](#wo-1), [cách dùng chung TypeScript](#wo-2) và [hợp đồng mới](#wo-4). Dùng [prompt dành cho Ning](#wo-12) và giao lần lượt phần chung, [9 màn web](#wo-7), [5 phần mobile](#wo-8). Không cần đọc thiết kế Oracle để viết React.

**Nam** giữ BE v1.1.1, API, dữ liệu, môi trường và gửi FCM. Xem các mốc B01–B08 trong bộ chung. Không giao hai AI cùng làm một API hoặc cùng sửa bộ gọi HTTP.

## Điều cần xác nhận trước khi ghép

File 04 là bản thay thế cho hợp đồng cũ. A05 bắt buộc registrationSeq. Dùng bản mới trên cả BE, web, app và fixture. Ghi phản hồi C01–C09, người chốt và ngày vào `contracts/CHANGELOG.md` trước khi đóng băng B01. Chưa có biên bản thì coi là dự thảo. Mọi sửa đổi sau đó phải phát hành đồng bộ.

| Ai xác nhận | Nội dung | Bằng chứng đầu ra |
|---|---|---|
| Nam và Ning | C01–C02, nhất là ticket khác ID, CD duyệt, phạm vi mô phỏng | Cặp ví dụ T1/T2 và trạng thái sau T10 |
| Nam và Ning | C03–C06, hạn, lịch, lịch sử và quyền bằng chứng | Một lịch 60 phút, một WO đổi FT |
| Hai bên tích hợp | C07–C09, số thứ tự đăng ký máy, giới hạn ảnh, token FCM | Thử A05 đảo thứ tự, ảnh 24 triệu pixel, alarm xen sau PUT và đích nhận A08 |
| Ning và Nam | Địa chỉ LAN, Origin web, người có quyền dự án Firebase, hai máy Android | Ghi vào biên bản thử, không ghi khóa |

## Các thay đổi cần đọc trước

**Từ bản 3.1 đến 3.1.1** — Thêm registrationSeq vào A05 để chặn đăng ký cũ trên cùng máy. Giữ bindingId cho A02. Chốt mỗi ảnh tối đa 20.000.000 pixel và 5 MiB. Phân biệt khóa số của user, dòng device và các ID chuỗi. T03 không phân trang. Thống nhất biến cấu hình và lịch giao. Chạy E03, E04, E12, E25, E26 theo bước mới. Ning dùng [prompt](#wo-12) và [hợp đồng](#wo-4) trong cùng gói.

**Phạm vi kế thừa từ đợt nâng bản 3.0**

- Có **26 thao tác**, gồm A09. Không có API báo hết cảnh báo hay tra trạng thái nguồn. Giữ 7 trạng thái và 10 phép chuyển.
- Web bổ sung lịch sử FT. Lịch có FT và thời lượng, cả Chạy ngay lẫn lịch tự chạy đều giao thẳng nếu FT còn hoạt động. CD chỉ nhập hạn khi tạo tay hoặc giao WO chưa có hạn.
- App dùng React Native, TypeScript, Expo development build và React Native Firebase. T10 chỉ đưa tới Chờ phê duyệt. FT nhận lại phải bấm Tiếp nhận lần nữa.
- Bộ dùng chung của Ning chứa DTO và lời gọi REST. QA có mã E riêng để tránh nhầm với ca Q của BE. Dùng lại Oracle, Spring Boot, Redis, MinIO và luồng nghiệp vụ hiện có.

## Trình tự 5 ngày dự kiến

| Ngày | Nam · BE | Ning · Web và Android | Đầu ra để ghép |
|---|---|---|---|
| 1 | B01, B02, bắt đầu B03 | TS1–TS3, W01, M01 và chuẩn bị M02 | Ví dụ đã so 26 API, hai client đọc được mẫu. Thử build native sớm. Chưa coi mock là API thật |
| 2 | Hoàn tất B03, B04, nhánh chữ B05 | W02–W03, M02–M03, nộp chữ M04 | A01, A05 và thử A08 MOCK. Tạo tay → nhận → nộp chữ → CD duyệt qua HTTP. Nếu có đủ cấu hình thử FCM riêng sau B03 |
| 3 | Hoàn tất B05 và B06, bắt đầu B07 | W04, M04, chuẩn bị W05 và W07 | PUT thật và GET ảnh, N01, A09. Dùng fixture cho lịch khi B07 chưa có HTTP |
| 4 | Hoàn tất B07, B08 và đối chiếu OpenAPI | W05–W07, M05, ghép hai máy | Lịch thật, Chạy ngay, thống kê, E25 và xác minh đích gửi. Bổ sung kiểm thử còn thiếu từ các mốc trước |
| 5 | Giữ ổn định môi trường, chạy lại sau sửa | Hai lượt tổng duyệt độc lập | Lưu bằng chứng cho ba nguồn và hai Android. Tách rõ HTTP + MOCK với FCM thật |

Mốc ngày là mục tiêu, chưa có số liệu tốc độ. Nếu trễ, giữ đường đi ngày 2 và thử upload, thiết bị sớm. Giảm trang trí, báo rõ ca chưa đạt. Khi thiếu Firebase hoặc máy, tiếp tục MOCK. Không kết luận đã nhận push thật. Trước khi bàn giao, đối chiếu [kịch bản 10 phút](#wo-11) và [biên bản E](#wo-9).

---

<a id="wo-12"></a>

# 12 · Prompt triển khai và bàn giao giữa các AI

Đặt bộ tài liệu vào `docs/wo-v3.1.1/` hoặc thay đường dẫn. Các khối bên dưới dùng khi chủ dự án giao triển khai. Nếu cầm bản gộp Markdown, dùng số chương tương ứng. Không cần nhớ chat trước. Trạng thái phản hồi C01–C09 căn cứ biên bản thực tế của Nam và Ning.

## 1. Ning dùng một AI cho cả hai ứng dụng

```text
Tôi là Ning, phụ trách React web và React Native Android. Hãy đọc tài liệu WO Demo v3.1.1 trong docs/wo-v3.1.1/ hoặc bản gộp tôi cung cấp. Đọc 00, 01, 02, 04, 05, 07, 08, 09, 10, 11, 12. API Contract v1.1.1 nằm ở 04. Đọc hướng dẫn repo và kiểm tra git status, cấu trúc, lockfile, SDK. Giữ thay đổi hiện có. Chỉ làm phần client và test client, không sửa BE của Nguyễn Xuân Nam, DB, infra hay contracts.

Ánh xạ web, mobile và gói TypeScript chung vào repo. Nếu trống dùng cấu trúc 02. Làm TS1–TS3 trước, kiểm tra 26 operationId, sau đó W01 và M01–M02. Ưu tiên tạo tay có FT, nhận việc, hoàn thành bằng chữ rồi CD duyệt trên web. Nối ảnh thật. Tiếp tục W04–W07, phần M còn lại và test trong 09. Chuẩn bị cấu hình và bản native sớm. Chỉ thử FCM khi có adapter gửi thật, quyền và thiết bị. Nếu chưa có Firebase vẫn làm bản MOCK. Khi API chưa sẵn sàng dùng fixture theo 04, ghi rõ từng phần chưa ghép. Khi có BE chuyển HTTP và chạy lại. Không dựng backend riêng.

Bàn giao đúng 9 màn web và 5 phần Android. Thực hiện từng bước của 07 và 08. Dùng chung DTO, hàm HTTP và mẫu JSON. Không cho polling thay version trong form. Không gán lại khi T11 not_ok hoặc L04 đã giao. T10 luôn chờ CD. FT chỉ thấy bằng chứng của mình. Thử A09 nhiều lượt, 409 sau PUT và logout muộn. Nếu phản hồi thật khác 04, ghi sai lệch, giữ phần độc lập chạy được và báo Nam, không tự đổi contract.

Dùng Contract v1.1.1 trong file 04. A05 lưu registrationSeq theo bản cài, không đặt lại khi logout, xử lý 409 STALE_DEVICE_REGISTRATION. A02 dùng bindingId. T03 trả đối tượng không phân trang. App thu nhỏ ảnh trên 20.000.000 pixel, đo lại byte, giữ giới hạn 5 MiB. Thử E03, E04, E12, E25 và E26 trước khi kết luận.

Mỗi mốc chạy typecheck, test, lint và build phù hợp, sửa lỗi rồi báo theo mục 6. Tách kết quả fixture, API thật, native, MOCK, FCM. Không tự tạo dự án dịch vụ, gửi tin tới người ngoài, deploy hay ghi bí mật vào repo. Kết thúc với hướng dẫn chạy từ checkout sạch, phiên bản và danh sách ca đã thực chạy.
```

## 2. Ning chia hai AI song song

Chọn **một** người khởi tạo workspace. Nếu chỉ có hai AI, giao phần chuẩn bị sau cho AI Web, đợi bàn giao TS1–TS3 rồi mới giao đồng thời Web và Mobile. AI Mobile có thể khảo sát SDK và chuẩn bị test của mình trong lúc chờ.

### Chuẩn bị phần chung

```text
Đọc 00, 02, 04 và 10 của WO Demo v3.1.1. Tôi giao bạn phần chung của Ning. Kiểm tra repo, tạo hoặc ánh xạ workspace, khung hai ứng dụng tối thiểu, lockfile và packages/wo-client. Làm TS1–TS3 theo 02. TypeScript thuần, request và response cho đủ 26 operationId, truyền transport và JWT từ bên ngoài, không phụ thuộc nền tảng. So method, path, role, mẫu JSON và lỗi với 04. Kiểm thử receipt, 204, A09, bindingId, phân trang, version và key. Xác minh web và mobile cùng import được gói. Ghi đường dẫn, revision, lệnh build, cách khởi tạo client, fixture và quy tắc yêu cầu thêm dependency. Chưa sửa nghiệp vụ giao diện hoặc BE. Bàn giao cho hai AI. Kiểm tra registrationSeq trên request A05, kiểu ID chuỗi và số, lỗi STALE_DEVICE_REGISTRATION, T03 không phân trang.
```

### AI Web

```text
Tôi giao bạn W01–W07 ở file 07 của WO Demo v3.1.1. Đọc 00, 01, 02, 04, 05, 07, 09–11. Chỉ sửa web và test web. Dùng gói chung từ TS1–TS3. Báo người phụ trách chung nếu thiếu type, dependency hoặc cần đổi lockfile gốc. Không tạo thêm HTTP client riêng. Theo chín route của file 07, làm W01–W03 trước. Kiểm tra hai vai trò, bộ lọc, polling 5 giây không mất nháp, 409, T04 khi hạn có hoặc thiếu, T11 đúng một lần, N01 giữ hai ID, lịch tự giao, A09 theo ngày giao và ảnh theo lượt. Dùng mẫu khi chờ API. Bàn giao test màn hình, build, lệnh chạy và các ca E tương ứng, tách HTTP khỏi fixture. Không sửa backend, mobile, contracts hoặc tự cấp quyền ADMIN. A06 và A09 dùng user.id, A07 và A08 dùng id số của Device. T03 đọc WoDetailDto, không gắn page, size, sort.
```

### AI Mobile

```text
Tôi giao bạn M01–M05 ở file 08 của WO Demo v3.1.1. Đọc 00, 01, 02, 04, 05, 08–11. Chỉ sửa mobile và test mobile. Dùng React Native TypeScript, Expo development build và adapter React Native Firebase theo 10, gói chung TS1–TS3. Báo người phụ trách chung nếu cần thêm dependency hay đổi lockfile. Làm bản không phụ thuộc Firebase trước, tách FIXTURE/HTTP với MOCK/FCM. Thử native và tương thích token sớm nếu có điều kiện. Triển khai đủ 5 phần, bốn tab, logout kèm bindingId, T05 trả receipt, nhận lại khi CD không duyệt, T09 rồi PUT nhị phân rồi T10, 409 sau upload, mở thông báo theo phiên hiện tại. Không đưa thông tin server vào app. Bàn giao phiên bản, lệnh, test, bản cài nếu build được, bằng chứng thật và ca BLOCKED. Không sửa web, BE hoặc contract. Mọi A05 phải có registrationSeq tăng theo bản cài, không đặt lại khi logout. Thử request cũ tới sau. Thu nhỏ ảnh vượt 20.000.000 pixel và kiểm tra lại byte trước T09.
```

## 4. QA tích hợp

```text
Đọc 00–02, 04–05 và 09–11 của WO Demo v3.1.1. Chỉ ghi vào qa/ và báo cáo. Kiểm tra E01–E32 theo từng tầng và chạy kịch bản hai lượt với dữ liệu mới nếu đủ thiết bị. Báo thiếu cấu hình theo ca, tiếp tục ca độc lập. Kiểm tra người nhận và người không được nhận, A09 của FT cũ, 409 khi polling, quyền URL, hai lượt bằng chứng và đúng 12 event. Không sửa mã sản phẩm hoặc tạo route kiểm thử. Ghi mode, revision, PASS, FAIL, BLOCKED, NOT_RUN và bằng chứng đã lọc. Không lấy MOCK làm kết quả FCM hay dùng fixture để chứng nhận ghép thật.
```

## 5. Quy tắc khi hai phía thấy sai lệch

Tra đúng operationId trong 04. Ghi mã C liên quan, bước tái hiện, request đã bỏ bí mật, kết quả thực tế kèm HTTP và traceId, kết quả mong đợi, mức ảnh hưởng và chủ sửa. Nếu sai implementation thì sửa bên sai và thêm ca hồi quy. Nếu thiếu trường trong hợp đồng, Nam và Ning cùng chốt ví dụ, cập nhật phiên bản chung rồi chạy lại đúng ca. Không đoán trường mới, tạo alias hoặc lấy dữ liệu từ API khác để che lỗi.

## 6. Mẫu báo cáo và nối phiên

```text
Phần việc / người phụ trách / revision / phiên bản contract =
Đường dẫn sửa và đường dẫn giữ nguyên =
Mốc vừa xong / mốc còn thiếu =
Môi trường / thiết bị / chế độ dữ liệu / chế độ push =
Lệnh đã chạy / mã thoát / số test qua, lỗi, bỏ qua =
Mã E / ảnh hoặc log đã lọc / ticketId / version =
Sai lệch / bằng chứng / người xử lý =
Mốc tiếp theo và phụ thuộc =
```

Để nối phiên, đưa AI mới báo cáo gần nhất và đúng prompt vai trò. Yêu cầu nó kiểm tra lại file và kết quả thật, tiếp tục từ mốc chưa đạt đầu tiên. Không làm lại phần của AI khác.

---

<a id="wo-1"></a>

# 01 · Phạm vi demo và quyết định nghiệp vụ v3.1.1

Nam phụ trách Java Spring Boot và hạ tầng. Ning phụ trách React web quản trị và ứng dụng React Native cho FT. ADMIN, CD dùng web. FT dùng Android. GNOC, NOCPRO chỉ là tên nguồn mẫu. SYSTEM và SOURCE chỉ xuất hiện trong lịch sử.

## 1. Chỗ cần bổ sung và chỗ cần giữ

Đối chiếu đặc tả Ning ngày 17/12/2026 với bản cũ. Dùng hợp đồng v1.1.1 làm chuẩn triển khai dự kiến. Phản hồi C01–C09 ghi theo biên bản thực tế. Quy tắc Nam chốt về bằng chứng và nhận diện ticket giữ nguyên.

| Điểm khác nhau | Cách xử lý trong bản này | Vì sao và cách chứng minh |
|---|---|---|
| Ning cần lịch sử FT, v3 chỉ có danh sách theo chủ hiện tại | Thêm màn thứ 9 và A09 | B mất quyền sau khi giao C nhưng lịch sử của B vẫn còn |
| Lịch cũ chờ CD | Chuyển sang S01 và S02 trong một giao dịch khi FT hợp lệ | Không cần bấm Giao sau L04. FT bị khóa vẫn có WO về CD |
| Hạn xử lý chưa thống nhất | T01 luôn có hạn, T04 chỉ bổ sung lúc thiếu, lịch tính từ giờ tạo thực tế | Ca bù lúc 09:30 thêm 60 phút hết hạn 10:30 |
| Ning giả định gộp theo mã và trạm | Giữ khóa duy nhất suốt đời theo sourceSystem và externalTicketId | Hai phiếu khác ID có thể là hai lệnh độc lập. Gộp làm mất dấu một phiếu |
| Ghi nhận cảnh báo bổ sung | Dùng alarms và receivedAt của T03. Chỉ nâng ưu tiên với alarm mới cùng ticket mở | Không tự tạo event đổi trạng thái. Nếu version đổi thì phải xem lại trước khi ghi |
| Mọi lượt bằng chứng | CD và ADMIN xem đầy đủ. FT chỉ xem của mình khi còn được đọc WO | FT mới nhận lý do cần sửa, không được nhận URL ảnh của người trước |
| Lỗi, upload, đăng xuất | Dùng fieldErrors[], uploads[].putUrl, bindingId, expectedVersion và Idempotency-Key của 04 | Tránh đặt sai trường, ghi đè thay đổi mới và gỡ nhầm liên kết |
| Máy X chuyển từ A sang B | A05 có registrationSeq tăng theo bản cài. A02 theo bindingId | Số 11 đến sau 12 bị từ chối kể cả khi JWT cũ vẫn hợp lệ. Không dùng lại số đã gửi |
| Tự động duyệt và báo trạng thái nguồn trong v3 | Hoãn cho demo này. CD xác nhận tất cả | Sau T10 còn chờ CD. Không có nút báo hết cảnh báo |
| Lưu kết quả push vào DB | Đề xuất dùng log có cấu trúc theo event và đích gửi trong demo | Không có API lịch sử push. Nếu sau này cần tra cứu bền vững, mở thay đổi riêng |

## 2. Ba điểm vào

1. **MANUAL** — CD nhập title, priority và hạn tương lai. Có thể thêm mô tả, đối tượng và FT hoạt động. Không chọn FT thì chờ CD. Chọn thì chờ FT ngay, có hai sự kiện. Không gọi giao thêm.
2. **ALARM** — N01 trong demo. Ticket mới tạo WO chờ CD, chưa có hạn. CD nhập hạn khi giao. CRITICAL → P1, MAJOR → P2, MINOR → P3, WARNING → P4. Gửi lại cùng alarm không tăng version. Khác alarm trên ticket mở thì gắn vào WO, tăng version một, giữ ưu tiên cao nhất. Sau CLOSED hoặc REJECTED_BY_CD luôn trả WO cũ. Không suy ra ID ticket từ mã hay trạm. Nếu nguồn thật chỉ có alarm thô, phải định nghĩa khóa với chủ nguồn trước khi nối.
3. **SCHEDULED** — ADMIN đặt tên, cron sáu trường theo giờ Việt Nam, ưu tiên, FT, số phút và bật/tắt. Lịch tắt vẫn cho Chạy ngay. FT còn hoạt động thì giao thẳng, kể cả khi thiếu token. FT mất hiệu lực thì chờ CD, giữ hạn, không gửi push. Lịch tự chạy có scheduledAt, Chạy ngay có scheduledAt null.

## 3. Diễn biến trên hai giao diện

| Lúc nào | Trên web | Trên thiết bị |
|---|---|---|
| Chờ CD | CD giao hoặc từ chối có lý do. ADMIN xem | Chưa có chủ, không xuất hiện |
| Chờ FT nhận | Xem FT và hạn | FT nhận hoặc từ chối kèm lý do. Trả việc thì mất quyền |
| Đang thực hiện | Xem tiến độ và lịch sử | Tạm dừng kèm lý do hoặc nộp |
| Tạm dừng | Hạn vẫn chạy | Chỉ tiếp tục |
| Chờ phê duyệt | CD duyệt hoặc chọn FT và lý do làm lại | Chỉ xem |
| Đã đóng | Xem lịch sử | FT cuối xem, không sửa |
| Đã từ chối | Xem lý do CD | Không còn việc trên máy |

Bằng chứng là mô tả có nội dung **hoặc** ít nhất một ảnh hợp lệ. Tối đa 5 ảnh JPEG/PNG, 5 MiB và 20.000.000 pixel mỗi ảnh. Một key sai làm hỏng cả lệnh có key đó. CD yêu cầu làm lại bằng đúng một T11 not_ok. Mặc định chọn FT cũ nếu còn hợp lệ, cho chọn FT khác. Tăng lượt và yêu cầu nhận lại. Không đổi hạn khi tạm dừng, trả hoặc làm lại.

## 4. Ranh giới

Thành công cần cả ba nguồn, chín màn web, năm phần mobile, timeline theo WO, báo cáo theo FT, ảnh thật và kiểm tra đích gửi trên hai Android. Kết quả chạy giả lập được báo riêng. Không mở rộng sang iOS, chấm KPI, AI duyệt, phân ca, nhắc hạn tự động, WebSocket, thao tác offline xếp hàng, tích hợp nguồn thật hoặc API quản lý ngoài 04. Khi thiếu dữ liệu cho một tính năng, ghi đề xuất và ví dụ cần thiết thay vì tự tạo endpoint.

---

<a id="wo-2"></a>

# 02 · Kiến trúc và cách chia việc cho nhiều AI

## 1. Một chủ cho mỗi phần

| Đầu mối | Vùng ghi đề xuất | Phần việc |
|---|---|---|
| Nam, AI BE | `backend/`, `infra/`, `contracts/` | OpenAPI, mẫu JSON chuẩn, Spring Boot, Oracle, Redis, MinIO và gửi FCM |
| Ning, AI phụ trách phần dùng chung | `packages/wo-client/` và cấu hình workspace gốc | DTO, client, fixture, lockfile chung và kiểm tra tích hợp |
| Ning, AI Web | `web/` | Next.js, React, TypeScript, phiên ADMIN/CD, chín màn, kiểm thử web |
| Ning, AI Mobile | `mobile/` | React Native, Expo development build, Android, phiên FT, chụp ảnh, thiết bị, nhận push |
| QA chung | `qa/` | Test liên đội, dữ liệu chạy riêng và báo cáo. Lỗi nào trả về đúng chủ phần đó |

Đây là bố cục đề xuất cho repo mới. Nếu đã có mã thì đọc hướng dẫn repo, kiểm tra trạng thái Git và ánh xạ các đường dẫn trước. Nếu chỉ có một AI cho Ning, chạy TS1–TS3 rồi xen kẽ W và M theo ngày ở file 00. Nếu nhiều AI, người phụ trách phần chung tạo khung và chốt phụ thuộc trước, sau đó Web và Mobile làm song song. Dùng nhánh riêng. Chỉ một người cập nhật lockfile gốc. Mọi yêu cầu thêm gói ghi rõ tên, nơi dùng và lý do.

**Đề xuất cho repo trống** — npm workspaces với `web`, `mobile`, `packages/wo-client`. Đặt tên gói dùng chung `@wo/client`. Xuất JavaScript đã biên dịch và khai báo TypeScript, build gói này trước hai ứng dụng. Nếu hai repo tách rời, phát hành cùng gói dưới dạng tarball nội bộ theo phiên bản và checksum, cài cùng bản ở hai nơi. Không chuyển đổi repo đang chạy chỉ vì ví dụ này. Kiểm tra [hướng dẫn workspace của Expo](https://docs.expo.dev/guides/monorepos/).

## 2. Đường đi dữ liệu

```text
React web (ADMIN, CD) ─┐
                       ├─ @wo/client → REST → Spring Boot → Oracle
React Native (FT) ─────┘                         ├─ Redis (khóa ngắn, quyền upload)
       │                                         ├─ MinIO (ký URL, kiểm ảnh)
       └─ PUT nhị phân vào MinIO theo URL T09     └─ sau commit → MOCK hoặc FCM → FT
Web và app chỉ đọc ảnh từ URL GET đã cấp ở T03
```

Chỉ BE quyết định trạng thái, version, quyền, hạn và đích gửi. Giao diện hiển thị kết quả server. Mỗi ứng dụng tạo client riêng và truyền cách lấy JWT của phiên hiện tại. Không đưa thư viện Next, React Native, Firebase, SecureStore hay truy cập bộ nhớ trình duyệt vào gói chung.

## 3. Việc đầu tiên của Ning

**TS1 · Kiểu và giới hạn** — Từ mục 8 file 04 lập `src/types.ts`, `src/enums.ts`, `src/operations.ts`. Phân biệt ticketId, mã WO, ID nguồn dạng chuỗi, deviceId và ID dòng thiết bị. Giữ nguyên null, mảng rỗng và trường có thể bỏ. Khai báo riêng kết quả FT trả việc, phiên đăng ký có bindingId, các lượt history và từng ảnh. Dùng UTC cho thời điểm trên mạng, đổi sang giờ Việt Nam ở biên hiển thị. Riêng from và to của A09 là ngày Việt Nam, không phải timestamp. Kiểm tra đủ 26 operationId duy nhất và build typecheck trước khi giao.

**Giới hạn bắt buộc** — User.id và Device.id là number. deviceId, bindingId, ID ngoài và traceId là string. Request A05 có registrationSeq kiểu number nguyên dương, không thêm vào A02 hay đòi response echo trường này. RegisteredDeviceDto có bindingId, DeviceDto trong A06 không có. Chỉ T02 dùng trang trong cặp T02/T03. T03 là WoDetailDto trực tiếp, ba mảng luôn có mặt. Không dùng wrapper tự thêm query page, size, sort cho T03.

**TS2 · HTTP** — Tạo `src/http.ts` và nhóm `auth`, `devices`, `tickets`, `history`, `alarms`, `schedules`, `dashboard`. Hàm khởi tạo nhận baseUrl, hàm đọc JWT, transport thay thế được và cơ chế hủy. Tên hàm đúng operationId. Lệnh ghi chỉ chạy sau thao tác người dùng. Không parse JSON cho 204, không gắn Bearer cho đăng nhập hoặc URL ký. Tránh đặt default Authorization lên mọi host. Tách adapter PUT của app khỏi REST. Kiểm thử đường dẫn, query ngày, enum cách nhau bằng dấu phẩy, header và JSON gửi thực tế. Không tự thêm tiền tố /api.

**TS3 · Dữ liệu thử** — Tạo `fixtures/` và transport giả theo từng thao tác, trạng thái thành công và lỗi. Có thể chạy chuỗi W và M bằng kịch bản từng bước trong test. Hai bộ nhớ cục bộ riêng không tự đồng bộ. Khi thử web điều khiển máy thật dùng chung BE demo. Nếu B01 chưa sẵn sàng, làm theo mẫu 04 và gắn nhãn tạm. Khi có OpenAPI 3.0.3 có info.version 1.1.1, so tập method + path, operationId, DTO nullable, enum, lỗi và ví dụ. Không tự phát sinh bản hợp đồng khác.

| Bộ mẫu | Dữ liệu cần có | Phát hiện sai sót |
|---|---|---|
| F-AUTH | User 31, Device 51, hai FT, A05 số 10, 12 rồi 11 và 12, 204, 401, 403, 409 STALE_DEVICE_REGISTRATION | Nhầm ID, ghi đè phiên, trộn role hoặc xử lý sai lỗi thiết bị |
| F-WO | 7 trạng thái, v1 chưa hạn, v2 đã giao, nhận v3, nộp v4, từ chối dạng receipt | Sai nút, tự đổi version, đọc thiếu trường |
| F-HISTORY | Mẫu A09 ở 04, thêm FT từ chối và đổi người | Một dòng mỗi WO, 1.020 giây, đúng người bị trả |
| F-IMG | Ảnh 20.000.000 và 24.000.000 pixel, PUT lỗi hoặc hết hạn, GET lỗi, 409 sau PUT, 422 và 503 | Không nộp thiếu ảnh ngầm hoặc lặp submit |
| F-SCHEDULE | FT còn hiệu lực, bị khóa, mất token, lịch tắt và chạy bù | Không gọi T04 thừa |
| F-PUSH | ASSIGNED, REASSIGNED, CLOSED và TEST có và không có phiên | Không mở nhầm việc hoặc mở hai lần |

**Điểm bàn giao để hai AI bắt đầu** — Giao kiểu public, cách khởi tạo client, lệnh chạy test và một ví dụ test cho từng ứng dụng. Web phải đọc được D01 từ mẫu. Mobile phải đọc T02 rồi mở T03 từ cùng bộ dữ liệu. Xác minh thay transport không yêu cầu sửa component. Thiếu trường phải báo ở đây trước khi để hai phía tự định nghĩa.

## 4. Tra cứu thao tác, màn hình và ca thử

Dấu gạch là không trực tiếp phụ trách. M05 quan sát A08 do web gọi. Cột cuối là ca tiêu biểu, không thay thế cả bộ test.

| Mã | Hàm TypeScript | Web | App | BE | Ca |
|---|---|---|---|---|---|
| A01 | `login` | W01 | M02 | B03 | E02 |
| A02 | `logout` | W01 | M02 | B03 | E03 |
| A03 | `listUsers` | W02/W03/W05/W06/W07 | — | B03 | E02 |
| A04 | `createUser` | W06 | — | B03 | E04 |
| A05 | `registerDevice` | — | M02 | B03 | E03 |
| A06 | `listDevices` | W06 | — | B03 | E04 |
| A07 | `removeDevice` | W06 | — | B03 | E04 |
| A08 | `testPush` | W06 | M05 | B03/B08 | E27 |
| A09 | `getFtHistory` | W07 | — | B06 | E23 |
| T01 | `createTicket` | W02 | — | B04 | E05 |
| T02 | `listTickets` | W02 | M02 | B04 | E06 |
| T03 | `getTicket` | W03 | M03 | B04/B05 | E07 |
| T04 | `assign` | W03 | — | B04 | E08 |
| T05 | `reject` | W03 | M03 | B04 | E09 |
| T06 | `accept` | — | M03 | B04 | E10 |
| T07 | `pause` | — | M03 | B04 | E10 |
| T08 | `resume` | — | M03 | B04 | E10 |
| T09 | `issueUploadUrls` | — | M04 | B05 | E12 |
| T10 | `complete` | — | M04 | B05 | E11 |
| T11 | `approve` | W03 | — | B05 | E15 |
| N01 | `receiveAlarm` | W04 | — | B06 | E17 |
| D01 | `getSummary` | W06 | — | B07 | E22 |
| L01 | `listSchedules` | W05 | — | B07 | E19 |
| L02 | `createSchedule` | W05 | — | B07 | E19 |
| L03 | `patchSchedule` | W05 | — | B07 | E19 |
| L04 | `runScheduleNow` | W05 | — | B07 | E20 |

## 5. Cách xử lý lỗi chung

| Kết quả | Hành động |
|---|---|
| 400 | Kiểm tra serializer, kiểu, query và trường thừa. Hiển thị lỗi an toàn cùng traceId nếu có |
| 401 | Trừ lỗi login, dừng tác vụ của phiên đó, xóa phiên và dữ liệu riêng rồi đăng nhập lại. Bỏ kết quả cũ đến sau đổi user |
| 403 | Báo thiếu quyền, thoát thao tác, không tự đổi vai trò |
| 404 | Với T03 xóa dữ liệu WO, nháp và ảnh không còn quyền, quay lại danh sách. Với A09 báo không tìm thấy FT |
| 409 | VERSION_CONFLICT hoặc INVALID_STATE thì đọc lại và cho xem thay đổi. KEY_REUSED kiểm tra ý định cũ. USERNAME_TAKEN báo tại tên. DEVICE_UNAVAILABLE làm mới danh sách máy. STALE_DEVICE_REGISTRATION chỉ áp dụng A05, bỏ yêu cầu cũ, không tự đăng ký lại từ phiên cũ |
| 422 | Gắn fieldErrors[].message cạnh trường tương ứng, lỗi còn lại hiện ở form. Giữ nội dung hợp lệ |
| 500, 503, lỗi mạng | Không khẳng định kết quả khi chưa chắc. Kiểm tra phiên và trạng thái trước khi thử lại. Không tự chạy lại POST, PATCH hoặc DELETE |

**Ghi lặp** — T01 và L04 tạo UUID mỗi ý định, giữ cùng khóa và nội dung khi thử lại sau mất phản hồi. N01 giữ hai ID ngoài. T04–T11 và L03 chụp expectedVersion lúc bắt đầu thao tác. Không thay bằng phiên bản mới của polling. Khi hủy request ở client, server có thể đã ghi. Đọc lại trước khi quyết định.

**Làm mới** — Cache phân vùng bằng môi trường, userId, route, bộ lọc, trang. Hủy hoặc bỏ qua kết quả cũ khi đổi phiên, bộ lọc hay WO. Với cùng WO không ghi đè phiên bản cao bằng phản hồi cũ. Sau lệnh ghi, làm mới chi tiết, danh sách, dashboard và lịch sử FT liên quan đang mở. Không đưa token, mật khẩu, URL ký hoặc ảnh thật vào fixtures, log hay Git.

---

<a id="wo-7"></a>

# 07 · Ning · Kế hoạch React web quản trị

Dùng Next.js, React, TypeScript. Giữ router của repo hiện có. Với dự án mới đề xuất App Router, mỗi route có page mỏng, phần tương tác đặt trong component client. Chỉ sửa web và test của web. Đọc [quy ước TypeScript](#wo-2), [04](#wo-4) và [05](#wo-5).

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

Chạy lint, typecheck, test component với transport giả, build và test trình duyệt trên BE thật theo [10](#wo-10). Tối thiểu có test modal qua hai chu kỳ polling, retry cùng khóa, dashboard mở đúng bộ lọc, giữ phiên theo vai trò và A09 nhiều lượt. Báo riêng từng màn, mã E, revision và lỗi chờ BE.

---

<a id="wo-8"></a>

# 08 · Ning · Kế hoạch React Native trên Android

React Native, TypeScript, Expo development build. Nhà cung cấp nhận thông báo thật là `@react-native-firebase/messaging` cùng `@react-native-firebase/app` theo đặc tả Ning. Chỉ một adapter nhận FCM và điều hướng. Dùng client từ [02](#wo-2), hợp đồng [04](#wo-4) và [cấu hình máy](#wo-10).

## 1. Năm phần giao diện

| Phần | Thành phần đề xuất | Nguồn dữ liệu | Đầu ra |
|---|---|---|---|
| Đăng nhập | LoginScreen, SessionProvider, DeviceBinding | A01, A05, A02 | Phiên FT, trạng thái liên kết máy |
| Việc của tôi | MyJobsScreen, StatusTabs, JobCard | T02 | Bốn tab, kéo để tải lại, phân trang |
| Chi tiết | JobDetailScreen, EvidenceHistory, ActionBar | T03, T05–T08 | Nút đúng trạng thái, lịch sử được phép |
| Hoàn thành | CompleteScreen, PhotoQueue | T09, PUT, T10 | Mô tả hoặc ảnh, tiến độ, xử lý lỗi |
| Thông báo | PushAdapter, PendingNavigation, banner và thông báo Android | FCM và T03 | Chạm thông báo để mở đúng WO |

Phần thứ năm là trải nghiệm nhận và mở thông báo, không cần màn hộp thư hay API liệt kê thông báo. Với repo mới đề xuất Expo Router, route login, jobs, jobs/[id] và jobs/[id]/complete. Nếu đang dùng React Navigation, giữ navigator hiện tại. Thanh hành động tránh bàn phím, có trạng thái gửi và nhãn rõ ràng.

## 2. Các bước giao việc

### M01 · Khung và bản chạy thử

**Đầu vào** TS1–TS3, file 10. Tạo `src/session`, `src/jobs`, `src/evidence`, `src/push`. Dùng một cổng PushAdapter với các chức năng kiểm tra quyền, đọc định danh nhận, theo dõi thay đổi, tiếp nhận sự kiện và hủy listener. Tách cấu hình transport và push.

- FIXTURE trả dữ liệu mẫu cục bộ. HTTP dùng địa chỉ API thật. MOCK chỉ thay việc gửi push, có thể chạy cùng HTTP và MinIO thật.
- Bản MOCK phải chạy khi chưa có cấu hình Google. Tách theo cấu hình build, loại plugin và phần native Firebase chưa cấu hình khỏi bản MOCK nếu cần. Không import hoặc khởi tạo Firebase từ entry dùng chung khi thiếu cấu hình. Nếu dùng hai cấu hình native, kiểm tra từng bản riêng. Không coi đổi biến JavaScript là đã đổi binary.
- Dựng luồng giả A và B, đồng hồ và mạng giả phục vụ test. Không đưa nút đổi người, token hay menu debug vào bản demo thật.

**Đạt** typecheck, test khởi động không Firebase, điều hướng đến danh sách. Ghi rõ nếu chưa chạy Android native. Khi có dự án Firebase, thử M05 ngay từ ngày 1 để lộ sớm lỗi build và đăng ký máy.

### M02 · Phiên FT, liên kết thiết bị, danh sách

**Đầu vào** M01, B03 rồi B04. Đăng nhập A01, kiểm tra role FT trước A05. Nếu ADMIN/CD, bỏ phiên và hướng dẫn dùng web. Lưu phiên trong kho bảo mật của ứng dụng. Khởi động lại kiểm tra hạn JWT trước khi đọc WO. Không có API refresh token trong demo.

1. Dùng một cặp bền vững gồm deviceId UUID của bản cài và bộ đếm registrationSeq. Tạo mới với số cục bộ 0. Trước khi gửi A05, chỉ một tác vụ có quyền tăng, lưu bền vững rồi mới gửi số mới từ 1 tới 999999999999999. Giữ cặp này qua logout, đổi FT và restart. Không lấy số từ đồng hồ hoặc version WO. Không đặt lại bộ đếm trên deviceId đã dùng. Nếu mất trạng thái lưu, gỡ liên kết cũ trên web quản trị trong môi trường demo và tạo cặp mới.
2. A05 gửi đủ deviceId, deviceName, platform ANDROID, pushToken và registrationSeq dạng số. MOCK dùng token thử riêng theo máy. Thiếu quyền hoặc chưa có token gửi null, vẫn cho phép đọc và xử lý việc. Mỗi ý định đổi quyền, đổi token và đăng ký lại đều cần số mới.
   - Kiểm tra phiên hiện tại cả trước khi cấp số và trước khi gửi. Gắn mỗi tác vụ với phiên và số đã cấp. Bỏ callback khác phiên hoặc cũ hơn yêu cầu hiện hành. Lưu bindingId mới nhất từ A05 thành công. Không đọc registrationSeq từ response.
   - 409 STALE_DEVICE_REGISTRATION nghĩa là server đã nhận số bằng hoặc lớn hơn. Bỏ request cũ, không nâng số để lặp lệnh cũ. Khi mất phản hồi, sau khi xác nhận phiên và quyền, chỉ người dùng hiện hành được khởi tạo lần đăng ký mới. Không tự lặp vô hạn. Ví dụ A số 10, A số 11 bị chậm, B số 12 thành công thì 11 tới sau phải bị từ chối. A02 của A không gỡ B.
3. Đăng xuất thì dừng listener và tác vụ của FT, A02 gửi đúng deviceId và bindingId trước khi bỏ JWT. Nếu chưa có bindingId, chỉ kết thúc phiên bằng `{}` và báo chưa xác minh gỡ máy. Xóa cache, ảnh tạm, nháp, thông báo cục bộ và điều hướng chờ. Nếu mất mạng, thông báo rõ chưa xác minh thu hồi máy, không cam kết đã ngừng push. Khi có mạng, đăng ký lại đúng người và nhờ ADMIN xác minh A06 trước khi thử máy dùng chung.
4. T02 lấy theo JWT, không dùng userId tùy ý để giới hạn. Trên mỗi thẻ hiện woCode, tiêu đề, ưu tiên, trạng thái, hạn và nguồn. Sắp theo server. Đổi tab không trộn trang. Kéo để làm mới từ trang đầu, tải thêm theo total và loại trùng ticketId. Khi quay lại ứng dụng hoặc về danh sách từ thao tác, đọc lại dữ liệu.

| Tab | Query status |
|---|---|
| Chờ nhận | WAITING_FT |
| Đang thực hiện | IN_PROGRESS,PAUSED |
| Chờ phê duyệt | PENDING_APPROVAL |
| Đã đóng | CLOSED |

**Đạt** E02–E03, E06, E26. Máy X chuyển A sang B không còn cache A. Đăng xuất A đến muộn không gỡ B.

### M03 · Chi tiết và điều khiển

**Đầu vào** B04. Mở bằng ticketId, đọc T03 trước khi cho thao tác. Không gửi query phân trang hoặc sort. Hiện nguồn, tiêu đề, mã, đối tượng, mô tả, ưu tiên, hạn, lượt và lastReworkReason nếu có. Hiện evidences mới nhất trước cùng reworkReason của từng lượt. Chỉ dùng ảnh của FT hiện tại. Không dựng ảnh từ objectKey. Nếu ảnh lỗi đọc lại T03 khi còn quyền.

| Trạng thái | Nút | Xử lý thành công |
|---|---|---|
| WAITING_FT | Tiếp nhận T06 hoặc Từ chối T05 kèm lý do | Nhận sang IN_PROGRESS. Từ chối trả receipt ba trường, bỏ WO và trở về danh sách |
| IN_PROGRESS | Tạm dừng T07 kèm lý do hoặc Hoàn thành | Tạm dừng sang PAUSED. Hoàn thành mở M04, chưa ghi |
| PAUSED | Tiếp tục T08 | IN_PROGRESS, giữ hạn |
| PENDING_APPROVAL, CLOSED | Chỉ đọc | Làm mới để xem quyết định của CD |
| WAITING_CD, REJECTED_BY_CD, 404 | Không thao tác | Bỏ cache chi tiết, nháp và liên kết ảnh, làm mới danh sách |

Lý do 1–500 ký tự sau trim. Mỗi T05–T10 dùng expectedVersion, chặn nhấn đôi. Chỉ đổi trạng thái sau phản hồi thành công. Khi nhận lại kể cả cùng FT, assignmentNo mới là lượt mới, cần T06 trước khi nộp. Với 409 đọc lại T03 và cho người dùng quyết định. Nếu không còn quyền thì không hiện dữ liệu cũ.

**Đạt** E07, E09–E10, E15–E16. T05 trả việc không cố giải mã receipt thành WoDto.

### M04 · Hoàn thành có thể phục hồi lỗi

**Đầu vào** B05. Tạo nháp trong phiên theo userId + ticketId + assignmentNo. Giữ version khi mở form. Hỏi quyền camera hoặc thư viện khi dùng. Từ chối quyền vẫn cho nhập chữ. Xem trước, bỏ ảnh, đổi ảnh, báo tiến độ từng file và lưu trạng thái chờ, đang tải, xong, lỗi. Không tự gửi nền sau khi đổi tài khoản.

1. Kiểm tra T03 còn IN_PROGRESS đúng phiên và lượt. Trim mô tả tối đa 2.000 ký tự. Rỗng cả hai thì báo thiếu bằng chứng. Chỉ chữ gọi thẳng T10 với imageKeys rỗng.
2. Chuyển sang JPEG hoặc PNG, đo kích thước thực. Nếu rộng × cao lớn hơn 20.000.000 pixel thì thu nhỏ giữ tỷ lệ, ví dụ 6000 × 4000 xuống 4800 × 3200. Sau khi xử lý mới đo lại cả kích thước và số byte. Tối đa 5 ảnh, mỗi ảnh 1–5.242.880 byte và tối đa 20.000.000 pixel. Nếu không đủ điều kiện thì báo cạnh ảnh trước T09. Không dùng chiều dài chuỗi base64. Khóa thứ tự danh sách khi bắt đầu upload.
3. T09 gửi expectedVersion và files theo mẫu 04, mỗi mục chỉ có contentType và sizeBytes, không gửi width hoặc height. Ghép uploads[i] với file[i]. Nếu số phần tử lệch thì báo sai hợp đồng, không gửi tiếp. T09 không tăng version.
4. PUT từng file nhị phân tới nguyên putUrl với headers server trả về, không JWT, không multipart, không nối base URL. Chỉ ghi nhận objectKey sau 2xx. Bản demo tải tuần tự để dễ phục hồi. Không log URL ký.
5. T10 chỉ gửi sau khi tất cả ảnh còn được chọn đã PUT thành công. Gửi expectedVersion, description nếu có, imageKeys đúng lượt. T10 thành công về PENDING_APPROVAL, xóa nháp, làm mới tab. Không tự hiển thị Đã đóng.
6. Khi CD trả việc, giữ lượt cũ ở lịch sử, giải thích lý do, bắt buộc nhận lại và nộp một bộ bằng chứng mới.

| Sự cố | Cách xử lý cụ thể |
|---|---|
| Một ảnh lỗi, chữ hợp lệ | Không tự bỏ ảnh. Cho thử lại hoặc để FT chủ động bỏ. Nếu bỏ hết và còn chữ thì xác nhận nộp chữ |
| URL hết hạn hoặc PUT 403 | Kiểm tra phiên, lượt, version. Xin link mới cho file lỗi hoặc hết hạn, PUT lại. Không chuyển URL sang T10 |
| Mất phản hồi T10 | Đọc T03 và đối chiếu lượt. Nếu đã nộp thì không lặp. Nếu vẫn đang làm đúng lượt thì cho thử lại sau xác nhận. Không xác minh được thì báo chưa rõ kết quả |
| Alarm mới làm 409 sau PUT | Tải T03, chỉ giữ file và chữ nếu đúng chủ, đúng lượt, IN_PROGRESS. Hiện thay đổi và yêu cầu FT xác nhận lại. Xin T09 mới và PUT lại trước T10 với version đã được xác nhận. Khi đã nộp, không gửi lần nữa |
| T10 trả 422 INVALID_IMAGE | Báo tại nhóm ảnh. Kiểm tra định dạng, kích thước, byte và hạn grant. Thay ảnh hoặc thu nhỏ rồi xin URL mới. Không tự bỏ ảnh để gửi chữ |
| 404, đổi chủ, đổi lượt | Bỏ key, file nháp và cache cũ. Không mang ảnh sang lượt sau |
| MinIO lỗi | Báo ảnh chưa xong. Chỉ gửi chữ nếu người dùng quyết định bỏ ảnh và nội dung hợp lệ |

**Đạt** E11–E16 và E25. Có test gửi chữ khi kho ảnh lỗi, test ảnh thật xem được trên web và test 409 giữa upload với submit.

### M05 · Nhận và mở thông báo

**Đầu vào** M02, cấu hình file 10. Kiểm thử handler bằng payload mục 7 file 04 trước khi có FCM. Bản thật dùng hai máy và B08.

- Xin quyền phù hợp thiết bị, kiểm tra kênh Android. Đăng ký A05 với registrationSeq mới khi có token hoặc token thay đổi, cập nhật bindingId. Kiểm tra lại sau khi quay lại ứng dụng. Thu hồi listener khi đổi phiên.
- Đang mở thì làm mới danh sách, hiện banner cho phép bấm. Ở nền hoặc khởi động từ thông báo thì chỉ điều hướng sau khi router sẵn sàng. Không tạo thêm thông báo trùng khi hệ thống đã hiển thị. Handler nền không tự hiển thị chi tiết WO.
- ASSIGNED, REASSIGNED và CLOSED lấy ticketId dạng chuỗi, kiểm tra là ID số dương. Phân biệt xử lý lúc nhận và lúc chạm để không nuốt lần chạm. Khử trùng điều hướng theo phiên + eventId. TEST chỉ báo thử, không mở WO.
- Khi chưa đăng nhập chỉ giữ ID chờ trong bộ nhớ. Khi đăng nhập xong gọi T03 theo phiên hiện tại. Nếu 404 thì báo “Việc không còn được giao cho bạn”, bỏ điều hướng chờ. Không dùng nội dung thông báo làm nguồn dữ liệu WO hoặc bằng chứng phân quyền.

**Đạt** E26–E30. Giao QA bản cài, phiên bản Android, cấu hình không bí mật, lệnh build, nội dung test JS, kiểm tra thiết bị, lỗi còn lại. Chỉ ghi nhận push thật khi thấy máy đúng nhận và máy đối chứng không nhận.

---

<a id="wo-5"></a>

# 05 · Ma trận trạng thái và tác dụng của từng lệnh

Mọi lệnh đi qua một dịch vụ chuyển trạng thái trong Spring Boot. Backend xác nhận danh tính, quyền và trạng thái ngay cả khi nhận lệnh từ script HTTP. Bảng này là chuẩn khi viết kiểm thử cho [API](#wo-4).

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

<a id="wo-10"></a>

# 10 · Chuẩn bị Docker, Android, MinIO và Firebase

**Tình trạng đầu vào** — Chọn máy cá nhân và Wi-Fi chung. Chưa chuẩn bị dự án Firebase hoặc hai máy thật. Các bước dưới đây dành cho giai đoạn triển khai. Chưa khởi động dịch vụ, cài phần mềm, tạo dự án hay xác nhận mạng. Không đưa mật khẩu, JSON khóa riêng, token hoặc URL ký còn hiệu lực vào báo cáo.

## 1. Kiểm tra trên Windows trước khi chia việc

Nam kiểm tra Docker Engine, Compose, Java và Maven Wrapper. Ning kiểm tra Node LTS tương thích với [Next.js](https://nextjs.org/docs/app/getting-started/installation), [Expo](https://docs.expo.dev/get-started/create-a-project/), Android SDK, adb và Gradle. Ghi phiên bản thực tế từng máy, đối chiếu PATH và JAVA_HOME với công cụ repo đang dùng. Chỉ có Docker CLI chưa chứng minh Engine hoạt động. Máy ảo giúp kiểm tra giao diện, chưa đủ để nghiệm thu hai máy thật.

**Lệnh khảo sát PowerShell** — Chạy ở giai đoạn triển khai trước khi thay cấu hình. Nếu tệp thực thi không có, ghi rõ công cụ cần bổ sung.

```powershell
Get-Command node,npm,java,docker,adb -All
node --version
node -p "process.release.lts"
npm.cmd --version
java -version
Test-Path -LiteralPath "$env:JAVA_HOME\bin\javac.exe"
docker context show
docker version
docker compose version
adb version
```

Chỉ khi đường dẫn tồn tại và khớp yêu cầu build, có thể chọn tạm JDK trong terminal hiện tại. Mở terminal mới để quay lại cấu hình cũ. Xác minh bằng `.\mvnw.cmd -version` trong backend và `.\gradlew.bat -version` ở dự án Android sau khi sinh build native.

```powershell
$jdk = 'C:\Program Files\Android\Android Studio\jbr'
if (Test-Path -LiteralPath "$jdk\bin\javac.exe") {
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin" + [IO.Path]::PathSeparator + $env:Path
    javac -version
}
```

Với Node, kiểm tra phiên bản ở cả `node`, `npm.cmd` và `npx.cmd` trước khi chạy. Nếu dùng thư mục khác, đưa thư mục đã xác minh lên đầu PATH của riêng terminal đó theo cách tương tự. Tránh thay đổi toàn máy chỉ để chạy demo.

## 2. Dịch vụ và địa chỉ

Đề xuất chạy Spring Boot và Next.js trực tiếp trên máy. Oracle, Redis, MinIO trong Docker Compose. Ví dụ IP máy tính là `192.168.1.20`. Thay bằng IPv4 thật của card Wi-Fi đang dùng. Thiết bị phải truy cập được lẫn nhau và có Internet khi dùng FCM.

| Thành phần | Địa chỉ từ máy tính | Thiết bị ngoài |
|---|---|---|
| Web | http://localhost:3000 | Không bắt buộc mở cho điện thoại |
| API | http://localhost:8080 | `http://192.168.1.20:8080` |
| Oracle | `127.0.0.1:1521/FREEPDB1` nếu dịch vụ DB xác nhận tên này | Không công khai |
| Redis | `127.0.0.1:6379` | Không công khai |
| MinIO dịch vụ | `http://127.0.0.1:9000` | `http://192.168.1.20:9000` để PUT/GET |
| MinIO console | `http://127.0.0.1:9001` | Không công khai |

Nếu đưa backend vào Compose sau này, kết nối nội bộ theo [tên service Compose](https://docs.docker.com/compose/how-tos/networking/). Không trả tên service cho trình duyệt hay điện thoại. Dùng mạng riêng tin cậy, dữ liệu và mật khẩu thử riêng, tránh mở cổng ra Internet. HTTP chỉ là ví dụ thử nội bộ. Ưu tiên HTTPS nếu đã có cấu hình tin cậy.

### Thiết lập cho Backend

1. B02 kiểm tra tag `gvenzl/oracle-free:23-slim` từ [danh sách Oracle Free](https://github.com/gvenzl/oci-oracle-free). Chọn Redis và bản MinIO khả dụng có nguồn gốc xác định, kiểm tra điều kiện phân phối tại [dự án MinIO](https://github.com/minio/minio). Khóa tag hoặc digest đã chạy thử, ghi cách tái tạo. Không tự đổi hệ quản trị hay kho ảnh nếu thiếu image.
2. Tạo `infra/compose.yaml` cho ba dịch vụ, healthcheck và volume riêng. Dùng schema ứng dụng riêng, tài khoản kho ảnh chỉ cần quyền trên bucket thử. Mật khẩu và JWT secret lấy từ cấu hình cục bộ không commit. Ghi tên biến và ví dụ trống vào tệp mẫu.
3. Tạo bucket `wo-demo` riêng tư, kiểm tra backend ghi và đọc được. Đặt endpoint ký URL thành địa chỉ LAN từ đầu, ký đúng host, port và region của MinIO. Không thay chuỗi host sau khi ký.
4. Đọc biến cho từng tiến trình. Compose đọc tệp môi trường của Compose. Spring Boot chạy trên host phải nhận biến tương ứng qua terminal hoặc cấu hình chạy của IDE. Tệp `.env` của ứng dụng này không tự cấp biến cho ứng dụng khác.

| Nơi đặt | Tên đề xuất | Giá trị mẫu hoặc nguồn |
|---|---|---|
| Backend | SPRING_PROFILES_ACTIVE, SERVER_PORT | demo, 8080. Với profile it dùng cổng thử riêng |
| Backend | SPRING_DATASOURCE_URL | `jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1` |
| Backend | SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD | Schema riêng WO_DEMO hoặc WO_IT, mật khẩu riêng |
| Backend | JWT_SECRET_BASE64, ACCESS_TOKEN_TTL | Khóa Base64 tối thiểu 32 byte sau giải mã, TTL đề xuất PT8H. Chỉ Nam cấu hình |
| Backend | SEED_ADMIN_PASSWORD, SEED_CD_PASSWORD, SEED_FTA_PASSWORD, SEED_FTB_PASSWORD | Chỉ khởi tạo lần đầu, không gửi bí mật qua client |
| Backend | SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PORT, SPRING_DATA_REDIS_DATABASE | 127.0.0.1, 6379, database 0 hoặc 1. Nếu có mật khẩu dùng SPRING_DATA_REDIS_PASSWORD |
| Backend | MINIO_ENDPOINT, MINIO_PUBLIC_ENDPOINT | Địa chỉ máy chủ và địa chỉ LAN trong bảng trên |
| Backend | MINIO_BUCKET, MINIO_REGION, MINIO_ACCESS_KEY, MINIO_SECRET_KEY | wo-demo hoặc wo-it, region khớp server và credential dành riêng |
| Backend | PUSH_PROVIDER | `MOCK` lúc đầu, `FCM` khi cấu hình đủ |
| Backend | GOOGLE_APPLICATION_CREDENTIALS, FIREBASE_PROJECT_ID | Chỉ FCM, đường dẫn tới khóa ngoài repo và ID đúng dự án của Android |
| Backend | SCHEDULE_ENABLED, SCHEDULE_ZONE | true, Asia/Ho_Chi_Minh. Trong it chỉ bật bộ quét khi thử lịch |
| Backend | WEB_ALLOWED_ORIGINS, DEMO_ALARM_ENABLED | Origin cụ thể của web, ngăn bằng dấu phẩy nếu có nhiều giá trị. N01 chỉ bật ở demo/it |
| Web | NEXT_PUBLIC_API_BASE_URL | `http://localhost:8080` nếu web và API cùng máy, IP LAN của Nam nếu chạy khác máy |
| Web và app | NEXT_PUBLIC_DATA_MODE, EXPO_PUBLIC_DATA_MODE | Đề xuất FIXTURE hoặc HTTP. Chỉ dùng biến đúng nền tảng |
| App | EXPO_PUBLIC_API_BASE_URL | `http://192.168.1.20:8080` |
| App | EXPO_PUBLIC_PUSH_PROVIDER | `MOCK` hoặc `FCM` đồng bộ backend |

Cho phép origin chính xác của web khi cấu hình CORS. Các biến public không chứa bí mật. Kiểm tra API chỉ nghe trên giao diện LAN cần thiết và tường lửa cho phép kết nối từ mạng thử tới 8080, 9000. Không tắt tường lửa toàn máy.

### Thứ tự chạy sau khi đã có mã nguồn

Từ thư mục gốc, sau khi đã tạo cấu hình và tệp khóa. Lệnh minh họa theo cách tổ chức mới, đổi theo lệnh đã kiểm chứng trong repo nếu khác.

```powershell
docker compose --env-file infra/.env -f infra/compose.yaml config --quiet
docker compose --env-file infra/.env -f infra/compose.yaml up -d
docker compose --env-file infra/.env -f infra/compose.yaml ps
```

- Terminal Backend ở `backend/` chạy `.\mvnw.cmd spring-boot:run`. Xác nhận Flyway hoàn tất và Swagger tải được. Kiểm tra A01 bằng tài khoản thử.
- Với npm workspaces đã có lockfile, ở gốc chạy `npm.cmd ci` một lần rồi `npm.cmd run build --workspace packages/wo-client`. Từ web chạy `npm.cmd run dev`. Nếu repo riêng chạy cài đặt theo lockfile từng repo. Mở ADMIN và CD ở hai phiên.
- Terminal Mobile ở `mobile/` chạy `npx.cmd expo run:android --device` khi đã cấu hình bản native và có máy đích. Sau khi đã cài bản phù hợp dùng `npx.cmd expo start --dev-client`. Thay đổi native cần build lại. Nếu repo khác bố cục, dùng lệnh tương ứng đã kiểm chứng.
- Khi kết thúc thử, dừng ứng dụng và dùng `docker compose --env-file infra/.env -f infra/compose.yaml stop`. Giữ volume và lịch sử. Không dùng thao tác xóa volume để làm sạch giữa hai lượt.

## 3. Chưa có Firebase và máy thật

Bật MOCK ở hai đầu, dùng hai liên kết thử A và B. QA kiểm tra đích trong nhật ký đã che token. Nếu chỉ có một máy ảo, dùng thêm client API để mô phỏng B. Tách dữ liệu thử này khỏi hai máy thật, gỡ các thiết bị thử trước khi bật FCM. Không tính việc gửi đến token giả là đã nhận push.

Thử một ảnh JPEG nhỏ bằng T09, PUT đúng URL, T10 và T03. Dùng trình duyệt mở link GET. Kiểm tra thêm từ điện thoại ngay khi mượn được một máy, không cần chờ đủ hai máy để thử ảnh.

## 4. Khi có quyền tạo Firebase và thiết bị

| Thứ tự | Người phụ trách | Việc phải làm và dấu hiệu đạt |
|---|---|---|
| 1 | Người có quyền Firebase và Mobile | Chốt package của app. Tạo hoặc chọn dự án demo, đăng ký Android đúng package rồi tải google-services.json theo [Firebase Android](https://firebase.google.com/docs/android/setup). Ghi lại project ID, không gửi khóa riêng qua chat. |
| 2 | Ning | Dùng expo-dev-client, @react-native-firebase/app và @react-native-firebase/messaging cùng phiên bản tương thích. Đặt android.package, android.googleServicesFile và config plugin cần thiết cho phiên bản đã chọn. Build lại development client. Xem [Expo và RNFirebase](https://docs.expo.dev/guides/using-firebase/) và [hướng dẫn cài đặt](https://rnfirebase.io/). Không dùng Expo Go để nghiệm thu |
| 3 | Backend | Cấp quyền gửi FCM cho danh tính backend trong cùng dự án. Kiểm tra API gửi được bật. Khi dùng file khóa trên máy riêng, đặt GOOGLE_APPLICATION_CREDENTIALS theo [Firebase Admin SDK](https://firebase.google.com/docs/admin/setup). Không nhúng file này vào web, APK hay Git. |
| 4 | Ning | Thiết lập kênh, xin quyền trên [Android](https://firebase.google.com/docs/cloud-messaging/android/client), lấy FCM registration token đúng loại v1.1.1 và theo dõi refresh. Kiểm tra bước tương thích ngay dưới bảng. Không gửi Expo push token hoặc tự thay bằng định danh khác |
| 5 | Backend và Mobile | Đổi cả hai cấu hình sang FCM, khởi động lại, đăng nhập và A05 với registrationSeq mới trên từng bản cài. ADMIN kiểm tra hai máy đúng chủ. A08 thử lần lượt từng máy. |
| 6 | QA | Chạy E26–E32. Quan sát cả máy đích và máy còn lại. Đối chiếu T03, timestamp và mã WO |

**Kiểm tra tương thích trước khi khóa phiên bản** — V1.1.1 dùng registration token. [React Native Firebase Messaging](https://rnfirebase.io/messaging/usage) và [Firebase Admin](https://firebase.google.com/docs/cloud-messaging/send/admin-sdk) nêu lộ trình chuyển sang Firebase Installation ID. Cặp getToken và onTokenRefresh thuộc API cũ, cần kiểm tra SDK thực tế còn cho phép khi chưa chuyển sang Installation ID messaging. Nam và Ning thử lấy token → A05 → A08 trên một máy ngay khi có cấu hình. Ghi phiên bản, mode và kết quả sau khi che token. Nếu SDK bắt buộc cơ chế mới, giữ MOCK, cùng sửa C09 và adapter hai phía trước khi thử lại. Không tráo FID vào trường pushToken hoặc nhầm với deviceId của bản cài.

**Mở thông báo** — Kiểm tra phương thức tương ứng phiên bản đã khóa cho sự kiện foreground, mở từ nền và mở khi khởi động theo [tài liệu xử lý thông báo](https://rnfirebase.io/messaging/notifications). Chỉ một nơi xử lý điều hướng. Kiểm tra quyền ở T03 sau khi phục hồi phiên.

Nếu không thể cấp quyền, không tự dùng dự án cá nhân khác. Ghi BLOCKED, tiếp tục kiểm tra MOCK và ghi hạng mục cần thử lại.

## 5. Chẩn đoán khi ghép

| Dấu hiệu | Kiểm tra theo thứ tự |
|---|---|
| Trình duyệt trên máy tính vào được, Android không vào được | IP Wi-Fi thay đổi, Wi-Fi khách chặn liên lạc, bind API, quyền mạng của app, tường lửa và [chính sách HTTP của Android](https://developer.android.com/privacy-and-security/security-config). Nếu cần ngoại lệ, giới hạn ở bản phát triển. |
| PUT bị 403 | Link hết hạn, host/port bị đổi, Content-Type khác, đồng hồ, header ký. Xin URL mới và giữ nguyên, không biến thành multipart. |
| Có token nhưng không nhận | So project ID, package, quyền, kênh, token hiện tại, chế độ hai đầu và phản hồi gửi. Kiểm tra app ở nền và mở lại. |
| Máy đổi chủ vẫn nhận nhầm | Dừng nghiệm thu, kiểm tra registrationSeq, bindingId, tác vụ A05 cũ, A06 và token hiện tại. Chạy lại E03 và E26 |
| Bấm thông báo mở sai | Kiểm tra ticketId nội bộ, phiên đăng nhập và T03. Không mở theo externalTicketId. |

## 6. Kiểm tra trước khi bàn giao

- Nam ghi địa chỉ API, MinIO và Origin web thực tế. Nếu Ning chạy Next trên laptop khác thì localhost trong trình duyệt chỉ về laptop đó. Cấu hình WEB_ALLOWED_ORIGINS theo origin đang mở, kiểm tra OPTIONS và GET ảnh. Đảm bảo điện thoại truy cập được cả cổng API và kho ảnh, internet cho FCM. Không mở mạng công cộng để vượt lỗi LAN.
- Khi địa chỉ LAN thay đổi, cập nhật API base, cấu hình ký và biến public, khởi động lại tiến trình cần thiết và xin URL mới. Không sửa URL đã cấp. Không đưa service account vào client, tệp chia sẻ hoặc log.
- Khung script đề xuất cho dự án mới. Trong web chạy `npm.cmd run lint`, `npm.cmd run typecheck`, `npm.cmd test` và `npm.cmd run build`. Trong mobile chạy `npm.cmd run typecheck`, `npm.cmd test` và `npx.cmd expo-doctor`, sau đó cài bản Android đúng mode. Gói chung có typecheck, test và build riêng. Với repo có sẵn dùng lệnh tương đương và ghi rõ. Các lệnh này cần mã dự án và scripts được tạo ở giai đoạn thực hiện.
- Mỗi người báo OS, Node, package manager, Expo SDK, React Native, RNFirebase hoặc Next thực chạy, revision, mode, kết quả và lỗi. Khi chưa có bộ phiên bản đã thử, không tuyên bố tương thích chỉ dựa vào tài liệu.

---

<a id="wo-9"></a>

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

<a id="wo-11"></a>

# 11 · Kịch bản 10 phút cho Nam và Ning

## 1. Trước giờ demo

Nam kiểm tra BE v1.1.1, Ning kiểm tra app và client cùng API Contract v1.1.1. A05 có registrationSeq mới mỗi lần đăng ký. Không reset bộ đếm khi chạy đợt tiếp theo. Dùng ảnh mẫu hợp lệ, tối đa 5 MiB và 20.000.000 pixel mỗi ảnh. Để riêng ca đảo thứ tự A05, alarm xen sau PUT và các lệnh thử lỗi khỏi WO chính.

Nam kiểm tra API, bucket, lịch chạy thật, trạng thái dữ liệu và log sự kiện. Ning mở hai phiên web riêng ADMIN và CD, hai Android đăng nhập FT A và B. Kiểm tra quyền thông báo và camera, thử một ảnh nhỏ, A06 đúng hai liên kết và A08 tới từng máy. Tắt các lịch thử khác thuộc đợt demo nếu có quyền để không làm nhiễu phép đo. Không xóa dữ liệu lịch sử.

Chuẩn bị một lịch **đang tắt** tên “Kiểm tra nguồn BTS”, P3, FT A, 60 phút. Ngoài giờ trình diễn cần có bằng chứng chạy theo mốc thật E21. Chọn mã đợt riêng, ví dụ DEMO-R01, ghi ticketId chính sau N01. Đặt hạn xử lý sau giờ hiện tại 2 giờ. Mỗi bước sau lấy version từ phản hồi vừa nhận. Không gửi thêm alarm vào WO chính giữa chừng.

## 2. Đường đi chính

| Thời gian | Người thao tác | Việc thực hiện và điểm cần chỉ ra |
|---|---|---|
| 00:00–00:45 | Ning, ADMIN | Dashboard và Nhân viên. Chỉ hai máy thuộc hai FT. Tách A08 thử khỏi thông báo nghiệp vụ |
| 00:45–01:20 | CD | N01 với GNOC, POWER_FAIL, BTS_HN_01, MAJOR, mã ticket mới và alarm A1. Hiện P2, Chờ CD, chưa có hạn |
| 01:20–02:00 | CD và A | T04 giao A, nhập hạn. A nhận thông báo, B không nhận. Chạm mở đúng WO |
| 02:00–02:45 | A rồi CD | T05 “Ngoài địa bàn”. A mất việc, web cập nhật. CD giao B, giữ hạn cũ, B nhận thông báo |
| 02:45–04:15 | B | Nhận, tạm dừng “Chờ cấp điện”, tiếp tục. Nộp mô tả “Đã kiểm tra nguồn”. Web hiển thị Chờ phê duyệt |
| 04:15–05:10 | CD | Không duyệt, lý do “Cần ảnh cầu dao”, chọn lại B. B nhận thông báo và thấy lý do |
| 05:10–06:30 | B | Bấm Tiếp nhận lần nữa, chụp một ảnh và nộp chỉ ảnh. Đợi PUT thành công. Web hiển thị ảnh lượt mới trên lời giải trình cũ |
| 06:30–07:15 | CD | Xem ảnh rồi duyệt đóng. B nhận CLOSED. Chỉ ra lịch sử đúng người và lý do |
| 07:15–08:10 | ADMIN | Bấm Chạy ngay trên lịch đã chuẩn bị. WO mới giao A ngay, hạn 60 phút. Không nhấn Giao thêm |
| 08:10–08:50 | CD | Tạo tay một WO riêng có hạn, không chọn FT. Chỉ ra nguồn MANUAL đang chờ CD mà chưa gửi push |
| 08:50–10:00 | ADMIN hoặc CD | Mở A09 theo ngày giao của B, tìm đúng WO chính. Hai lượt, một lần không duyệt. Mở A để thấy lý do trả. Đối chiếu D01 và danh sách |

Thứ tự nộp chữ trước rồi ảnh sau theo chuỗi kiểm tra trong API Contract. Có thể thử ảnh trước trong ca ngoài demo. Hai lần nộp đều phải qua CD.

## 3. Sổ đối soát WO chính

| Version sau lệnh | Lệnh | Event | Lượt | Trạng thái sau | Đích push |
|---|---|---|---|---|---|
| 1 | N01 | CREATED | 0 | WAITING_CD | — |
| 2 | T04 | ASSIGNED | 1 | WAITING_FT | A |
| 3 | T05 | FT_REJECTED | 1 | WAITING_CD | — |
| 4 | T04 | ASSIGNED | 2 | WAITING_FT | B |
| 5 | T06 | ACCEPTED | 2 | IN_PROGRESS | — |
| 6 | T07 | PAUSED | 2 | PAUSED | — |
| 7 | T08 | RESUMED | 2 | IN_PROGRESS | — |
| 8 | T10 | COMPLETED | 2 | PENDING_APPROVAL | — |
| 9 | T11 not_ok | REASSIGNED | 3 | WAITING_FT | B |
| 10 | T06 | ACCEPTED | 3 | IN_PROGRESS | — |
| 11 | T10 | COMPLETED | 3 | PENDING_APPROVAL | — |
| 12 | T11 ok | APPROVED | 3 | CLOSED | B |

T09 và PUT giữa v10 và v11 không tạo event. Tổng WO chính có 12 event, 3 lượt, 2 evidence, 4 ý định push. Lịch Chạy ngay thêm một ASSIGNED cho A thuộc WO khác. Tạo tay chưa chọn FT không phát thông báo. Trong bộ dữ liệu không có thao tác khác, D01 tăng 3 WO tương ứng CLOSED, WAITING_FT, WAITING_CD. Ghi số tăng so với đầu buổi, không giả định tổng ban đầu bằng 0.

## 4. Xử lý sự cố và chạy lại

- Push chậm thì ghi giờ và kiểm tra log, cho FT kéo làm mới để tiếp tục. Trình bày rõ phần vận chuyển push chưa được xác nhận. Nếu nhận sai người, dừng thử, kiểm tra A06 và binding rồi chạy lại ca lỗi.
- Ảnh lỗi thì xin lại link và dùng ảnh nhỏ. Nếu buộc chuyển sang chữ phải chủ động bỏ ảnh, ghi phần ảnh chưa đạt và bổ sung ca thật sau.
- Xung đột thì đọc T03. Nếu WO bị thay đổi bởi thử nghiệm khác, giữ dữ liệu và dùng ID đợt mới. Không sửa DB để làm đẹp số liệu.
- Chạy lại E32 với mã nguồn ngoài, khóa tạo và khóa chạy ngay mới. Lưu thời gian, ID, traceId đã lọc, ảnh chụp hoặc video được phép, ghi rõ mode. Bản ghi dự phòng là minh họa của lần chạy đã ghi, không thay cho bằng chứng buổi hiện tại.

---

<a id="wo-4"></a>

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
| L03 `PATCH /schedules/{id}` | `{"expectedVersion":2,"isActive":false}` | 200 Schedule. Sửa ít nhất một trong sáu trường tạo. Tính lại mốc chạy, tăng version |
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
