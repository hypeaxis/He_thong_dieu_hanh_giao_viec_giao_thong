# WO Demo v3.1.1 · Kế hoạch triển khai chung của Nam và Ning

**18/12/2026 · Bản bàn giao để triển khai theo API Contract v1.1.1.** Mục tiêu của buổi demo là nhìn thấy một WO đi từ web tới đúng điện thoại, qua một lần bị trả, có bằng chứng mới và được CD duyệt. Sau đó mở lịch sử nhân viên để chứng minh ai làm lượt nào.

**Ning bắt đầu tại đây** — Đọc [phạm vi và khác biệt](./01-SPEC-V3.1.1.md), [cách dùng chung TypeScript](./02-ARCHITECTURE.md) và [hợp đồng mới](./04-API-CONTRACT.md). Dùng [prompt dành cho Ning](./12-AI-PROMPTS.md) và giao lần lượt phần chung, [9 màn web](./07-WEB-PLAN.md), [5 phần mobile](./08-MOBILE-PLAN.md). Không cần đọc thiết kế Oracle để viết React.

**Nam** giữ BE v1.1.1, API, dữ liệu, môi trường và gửi FCM. Xem [mốc giao cho Ning](./06-BACKEND-PLAN.md). Không giao hai AI cùng làm một API hoặc cùng sửa bộ gọi HTTP.

## Điều cần xác nhận trước khi ghép

File 04 là bản thay thế cho hợp đồng cũ. A05 bắt buộc registrationSeq. Dùng bản mới trên cả BE, web, app và fixture. Ghi phản hồi C01–C09, người chốt và ngày vào `contracts/CHANGELOG.md` trước khi đóng băng B01. Chưa có biên bản thì coi là dự thảo. Mọi sửa đổi sau đó phải phát hành đồng bộ.

| Ai xác nhận | Nội dung | Bằng chứng đầu ra |
|---|---|---|
| Nam và Ning | C01–C02, nhất là ticket khác ID, CD duyệt, phạm vi mô phỏng | Cặp ví dụ T1/T2 và trạng thái sau T10 |
| Nam và Ning | C03–C06, hạn, lịch, lịch sử và quyền bằng chứng | Một lịch 60 phút, một WO đổi FT |
| Hai bên tích hợp | C07–C09, số thứ tự đăng ký máy, giới hạn ảnh, token FCM | Thử A05 đảo thứ tự, ảnh 24 triệu pixel, alarm xen sau PUT và đích nhận A08 |
| Ning và Nam | Địa chỉ LAN, Origin web, người có quyền dự án Firebase, hai máy Android | Ghi vào biên bản thử, không ghi khóa |

## Các thay đổi cần đọc trước

**Từ bản 3.1 đến 3.1.1** — Thêm registrationSeq vào A05 để chặn đăng ký cũ trên cùng máy. Giữ bindingId cho A02. Chốt mỗi ảnh tối đa 20.000.000 pixel và 5 MiB. Phân biệt khóa số của user, dòng device và các ID chuỗi. T03 không phân trang. Thống nhất biến cấu hình và lịch giao. Chạy E03, E04, E12, E25, E26 theo bước mới. Ning dùng [prompt](./12-AI-PROMPTS.md) và [hợp đồng](./04-API-CONTRACT.md) trong cùng gói.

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

Mốc ngày là mục tiêu, chưa có số liệu tốc độ. Nếu trễ, giữ đường đi ngày 2 và thử upload, thiết bị sớm. Giảm trang trí, báo rõ ca chưa đạt. Khi thiếu Firebase hoặc máy, tiếp tục MOCK. Không kết luận đã nhận push thật. Trước khi bàn giao, đối chiếu [kịch bản 10 phút](./11-DEMO-SCRIPT.md) và [biên bản E](./09-TEST-PLAN.md).

## Bản đồ 13 tài liệu

- [00-README.md](./00-README.md) — Điểm xuất phát và tiến độ
- [01-SPEC-V3.1.1.md](./01-SPEC-V3.1.1.md) — Nghiệp vụ, quyết định giữ và sửa
- [02-ARCHITECTURE.md](./02-ARCHITECTURE.md) — Phân công, TypeScript, bộ giả lập, cách ghép
- [03-DATABASE.md](./03-DATABASE.md) — Oracle và migration dành cho Nam
- [04-API-CONTRACT.md](./04-API-CONTRACT.md) — API Contract v1.1.1, gồm cả mẫu JSON và mã lỗi
- [05-STATE-MACHINE.md](./05-STATE-MACHINE.md) — Trạng thái, phiên bản và lượt giao
- [06-BACKEND-PLAN.md](./06-BACKEND-PLAN.md) — Tám mốc BE và đầu ra liên đội
- [07-WEB-PLAN.md](./07-WEB-PLAN.md) — React web, W01–W07
- [08-MOBILE-PLAN.md](./08-MOBILE-PLAN.md) — React Native Android, M01–M05
- [09-TEST-PLAN.md](./09-TEST-PLAN.md) — Kiểm thử liên đội, E01–E32
- [10-ENVIRONMENT.md](./10-ENVIRONMENT.md) — Docker, LAN, Android và FCM
- [11-DEMO-SCRIPT.md](./11-DEMO-SCRIPT.md) — Thứ tự thao tác và số liệu mong đợi
- [12-AI-PROMPTS.md](./12-AI-PROMPTS.md) — Prompt, mẫu bàn giao và xử lý sai lệch

Bộ này là tài liệu. Mã nguồn, OpenAPI thực thi, bản cài Android và kết quả thử là đầu ra phải tạo về sau.
