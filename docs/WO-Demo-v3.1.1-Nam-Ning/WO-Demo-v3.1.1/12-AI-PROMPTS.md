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

## 3. Nam giao AI Backend

```text
Tôi là Nguyễn Xuân Nam. Triển khai riêng BE theo WO Backend v1.1.1 và các mốc B01–B08. Đối chiếu 03–06, 09–11 của bộ chung v3.1.1 để giao đúng đầu ra cho Ning. Xác minh 04 của hai bộ giống nhau. Không trộn API v3 cũ. Chỉ sửa backend, infra, contracts, test và tài liệu chạy BE. Bàn giao sớm OpenAPI, ví dụ và cấu hình không bí mật. Kiểm tra 7 bảng, 10 chuyển đổi, hạn, chống tạo trùng, A09 từng lượt, lịch giao thẳng, ảnh theo quyền và push sau commit. Cung cấp cách chạy lại từng ca BE, phân biệt Q của BE với E liên đội. Không tự sửa React web hoặc mobile. Ghi phản hồi C01–C09 theo thông tin thật, báo mục chưa chốt. So sánh registrationSeq trước thay đổi trên USER_DEVICES. T10 kiểm 20.000.000 pixel. Theo lịch ngày và mốc kiểm thử đã tách phần chờ API.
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

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
