# 11 · Kế hoạch triển khai theo tám mốc

Mọi công việc thuộc một AI Backend. Mỗi mã B có bốn bước đánh số. Gọi bước đầu của B01 là B01.1 khi ghi báo cáo. Chỉ đánh dấu bước khi có đầu ra và bằng chứng. Dừng riêng phần phụ thuộc bị chặn, tiếp tục phần độc lập.

| Ngày | Nam · BE | Ning · Web và Android | Đầu ra để ghép |
|---|---|---|---|
| 1 | B01, B02, bắt đầu B03 | TS1–TS3, W01, M01 và chuẩn bị M02 | Ví dụ đã so 26 API, hai client đọc được mẫu. Thử build native sớm. Chưa coi mock là API thật |
| 2 | Hoàn tất B03, B04, nhánh chữ B05 | W02–W03, M02–M03, nộp chữ M04 | A01, A05 và thử A08 MOCK. Tạo tay → nhận → nộp chữ → CD duyệt qua HTTP. Nếu có đủ cấu hình thử FCM riêng sau B03 |
| 3 | Hoàn tất B05 và B06, bắt đầu B07 | W04, M04, chuẩn bị W05 và W07 | PUT thật và GET ảnh, N01, A09. Dùng fixture cho lịch khi B07 chưa có HTTP |
| 4 | Hoàn tất B07, B08 và đối chiếu OpenAPI | W05–W07, M05, ghép hai máy | Lịch thật, Chạy ngay, thống kê, E25 và xác minh đích gửi. Bổ sung kiểm thử còn thiếu từ các mốc trước |
| 5 | Giữ ổn định môi trường, chạy lại sau sửa | Hai lượt tổng duyệt độc lập | Lưu bằng chứng cho ba nguồn và hai Android. Tách rõ HTTP + MOCK với FCM thật |

Đây là mục tiêu chung với kế hoạch WO Demo v3.1.1. Các mã TS, W, M và E chỉ để theo dõi phối hợp với Ning. AI của Nam thực hiện các mốc B và ca Q. Khi giao muộn, Nam báo mã API sẵn sàng qua HTTP và phần Ning tiếp tục dùng fixture. Không chờ đủ một mốc mới giao nhánh độc lập đã kiểm chứng.

**Cách chấm theo phụ thuộc** — Đánh dấu PARTIAL cho phần chưa thể thử. Q01 và E01 so mẫu tại B01, kiểm tra preflight khi B02 có server và đối chiếu đủ OpenAPI runtime ở B08. Ở B02 chỉ kiểm phần seed và khởi động lại của Q35. B03 thử quyền và liên kết thiết bị trên các API đã có. Q05 giao WO cần B04, Q03 gọi T11 và D01 lần lượt cần B05 và B07. Ở B04 thử S01–S07. Q08 xin link và Q09 nộp lúc PAUSED cần B05. Kiểm Q31 với S08–S10 ở B05 và SYSTEM giao lịch khi có B07. Chạy E25 sau B05 và B06. B08 kiểm lại Q01–Q35 đầy đủ gồm hai đợt dữ liệu và bản export của Q35. Q36 chỉ chứng minh kết nối gửi thử, không thay E26–E32.

## B01 · Hợp đồng và dữ liệu mẫu

**Điều kiện bắt đầu** — Không cần JVM, Docker hay Firebase. Đọc file 01, 03–05.

- [ ] **B01.1** Kiểm tra repo, giữ nguyên phần có sẵn. Ghi ánh xạ thư mục và khác biệt với đề xuất. Đối chiếu phản hồi Nam và Ning theo C01–C09. Ghi mục chưa thống nhất vào CHANGELOG, giữ bản dự thảo cho tới khi hai bên chốt.
- [ ] **B01.2** Lập OpenAPI 3.0.3, info.version 1.1.1 cho đúng 26 operationId theo file 04. Khai báo bearer mặc định, A01 public, Idempotency-Key, expectedVersion, path, query, oneOf, 204 và schema lỗi.
- [ ] **B01.3** Tạo ví dụ có đủ bảy trạng thái, T05 hai nhánh, T11 hai decision, bốn tổ hợp bằng chứng, N01 lặp, 401/403/404/409/422/503. Tách ví dụ cố ý sai khỏi mẫu hợp lệ. Thêm 400, A09 nhiều lượt, T04 có và không có hạn, N01 tăng ưu tiên, lịch giao ngay và FT mất hiệu lực. Bao gồm mã nguồn "00042", User 31 và Device 51, A05 có registrationSeq và lỗi 409 khi đảo thứ tự, ảnh vượt 20.000.000 pixel và T03 trả đủ ba mảng.
- [ ] **B01.4** Chạy parser và kiểm tra schema, không có $ref hỏng. So danh sách method/path bằng tập hợp, không chỉ đếm số lượng.

**Bàn giao** — contracts/openapi.yaml, contracts/fixtures/, contracts/CHANGELOG.md. Lưu phiên bản kiểm tra trước khi viết controller.

**Kiểm tra** — Q01 phần schema và ví dụ tĩnh. Ghi riêng phần chờ server, không chấm PASS toàn ca khi chưa có đối chiếu runtime.

## B02 · Khung ứng dụng, Docker, Flyway

**Điều kiện bắt đầu** — B01 và file 02, 03, 10.

- [ ] **B02.1** Xác minh JDK, Maven, Docker Server và thư mục dự án. Tạo hoặc tái sử dụng Wrapper. Chốt dependency tree theo file 02.
- [ ] **B02.2** Dựng Oracle, Redis, MinIO với volume riêng và kiểm tra health. Tạo profile demo, it và mẫu biến môi trường.
- [ ] **B02.3** Viết V1–V3, entity, repository và seed theo file 03. Thử validate trên schema mới rồi restart. Không dùng ddl-auto=update. Schema đã triển khai dùng migration tiếp theo, giữ bản cũ.
- [ ] **B02.4** Hoàn tất ApiError, TraceIdFilter, Clock, cấu hình trang, Swagger và cấu hình quyền mặc định. Kiểm tra lỗi khởi động có thông tin chẩn đoán đã ẩn bí mật.

**Bàn giao** — pom.xml, Wrapper, infra/compose.yaml, mẫu cấu hình, migration theo file 03, schema và báo cáo smoke.

**Kiểm tra** — Q02, phần seed và restart của Q35, preflight của Q01. Ghi kết quả Oracle thực tế, ping Redis, PUT/GET MinIO.

## B03 · Xác thực, danh tính, máy và MOCK

**Điều kiện bắt đầu** — B02. Đọc file 06, phần A01–A08.

- [ ] **B03.1** Viết lần lượt SecurityConfig, encoder, JwtService, ActorResolver và auth errors. Test A01 trước khi mở các route khác.
- [ ] **B03.2** A03 và A04 kiểm tra role, danh sách, trùng username. Seed không ghi đè user có sẵn.
- [ ] **B03.3** A05, A06, A07, A02. Kiểm tra registrationSeq và bindingId dưới khóa, A05 cũ sau đổi chủ, A02 cũ và gỡ đúng dòng.
- [ ] **B03.4** Thực hiện A08 bằng RecordingGateway giới hạn bộ nhớ. Đảm bảo có thể quan sát trong test, không cần mở route debug.

**Bàn giao** — A01–A08 (A09 ở B06), fixture bốn phiên thử, bộ test quyền và nhật ký MOCK.

**Kiểm tra** — Q04, Q24 và phần có thể thử của Q03, Q05, Q32. B03 dùng MOCK. Có thể ghép thử adapter thật sau B03 nếu có thiết bị và quyền.

## B04 · Tạo WO và vòng đời cơ bản

**Điều kiện bắt đầu** — B03. File 05 và 07.

- [ ] **B04.1** Viết TicketStateMachine cho S01–S07 và test bảng trước khi nối REST. Tạo entity event và ánh xạ DTO.
- [ ] **B04.2** T01 kiểm tra khóa chống lặp, hạn bắt buộc, giao ngay, rollback và log sự kiện. T02 phân trang và sort theo quyền. T03 trả một WoDetailDto không phân trang, có đủ ba mảng theo quyền.
- [ ] **B04.3** T04–T08 dùng một cổng transaction. Kiểm tra version, role, lý do và cách FT mất quyền. Phát ASSIGNED sau commit. T04 chỉ nhận hạn khi thiếu. Giữ nguyên hạn sau trả việc, pause và giao lại.
- [ ] **B04.4** Thử hai giao dịch thật, rollback có chủ đích và test ma trận ngoài luồng. Không cho phép arbitrary status từ request.

**Bàn giao** — 8 API T01–T08, lịch sử đọc được, test khóa và phân quyền FT.

**Kiểm tra** — Hoàn tất Q05, Q06, Q07, Q27. Thử phần đã có của Q08, Q09 và Q31. Hai POST cùng ý định không tạo thêm WO.

## B05 · Bằng chứng, duyệt và giao lại

**Điều kiện bắt đầu** — B04 và bucket riêng tư cho phần ảnh. File 08.

- [ ] **B05.1** Viết T10 chỉ chữ trước, S08 và kiểm tra evidence hiện tại. Sau đó T11 với S09/S10 và kiểm tra nhận lại.
- [ ] **B05.2** T09 ký link PUT, lưu Redis grant. Hoàn thiện nhánh T10 có ảnh và T03 có URL đọc. Kiểm tra số byte và key cuối.
- [ ] **B05.3** Xử lý lỗi từng bước, kiểm thử bỏ qua Redis/MinIO khi nộp chữ, mất link GET, ảnh sai lượt, nộp trùng.
- [ ] **B05.4** Kiểm tra giao lại cùng FT rồi khác FT. Ghi rõ version, hai lượt bằng chứng và đúng đích push. T03 sắp bằng chứng mới nhất trước, ghép lý do qua lượt kế tiếp. Kiểm tra quyền từng ảnh.

**Bàn giao** — T09–T11, T03 đầy đủ, bài thử WO tạo tay đi đến CLOSED.

**Kiểm tra** — Q10–Q14, Q28–Q30 phần ảnh, phần T11 của Q03, hoàn tất Q08 và Q09, thêm S08–S10 vào Q31. Dùng PUT/GET thật. Hoàn tất nhánh alarm của Q28 khi có B06.

## B06 · Cảnh báo mô phỏng và lịch sử nhân viên

**Điều kiện bắt đầu** — B05. File 09 mục 1–2.

- [ ] **B06.1** Làm N01 với cặp nguồn, ID alarm và unique. Thử concurrency khi Redis không dùng được.
- [ ] **B06.2** Kiểm tra cùng ticket thêm alarm, replay sau trạng thái cuối, nâng ưu tiên, giữ nguyên hạn và trạng thái. Thử race giữa hai bản tin khác alarmId.
- [ ] **B06.3** A09 lọc S02/S09 theo ngày giao, nhóm trước phân trang, ghép lượt và tính thời gian như file 09. Thử người từ chối, nhận lại, đổi FT.
- [ ] **B06.4** Kiểm tra S09 cạnh tranh S10, đối soát A09 với T03 và Oracle. Đo số truy vấn theo trang.

**Bàn giao** — N01, A09, test phát lại và báo cáo từng lượt FT.

**Kiểm tra** — Q15–Q20, Q33, nhánh N01 sau PUT trong Q28 và E25. Không cần nguồn ngoài thật.

## B07 · Lịch nền và thống kê

**Điều kiện bắt đầu** — B04. Có thể làm độc lập B06. File 09 mục 3–4.

- [ ] **B07.1** Tạo parser cron, kiểm tra vùng giờ, L01–L03 và version. Dùng Clock cố định trong test. Kiểm tra FT, durationMinutes và lệnh chỉ tắt lịch.
- [ ] **B07.2** L04 có khóa theo ý định. Viết scanner và transaction mỗi lịch, test thời gian ngủ, trùng mốc và lịch tắt. Dùng chung hàm tạo cho L04 và tick, thử FT hợp lệ, thiếu token và bị khóa.
- [ ] **B07.3** D01 tính mọi số đếm cùng thời điểm. Dùng lại predicate quá hạn của T02.
- [ ] **B07.4** Thử dữ liệu rỗng, dữ liệu đủ trạng thái, mốc hạn đúng now, nhiều mục trùng priority, hai worker tranh lịch.

**Bàn giao** — L01–L04, D01, test lịch tự chạy thật, so hạn theo giờ sinh và bảng đối chiếu summary.

**Kiểm tra** — Q21–Q23, Q34, phần D01 của Q03 và SYSTEM của Q31. Không dùng Chạy ngay thay bằng chứng lịch tự sinh.

## B08 · Kiểm tra chéo, adapter FCM và đóng gói

**Điều kiện bắt đầu** — B05, B06, B07. Được viết adapter sau B03.

- [ ] **B08.1** Cấu hình FCM có điều kiện, stub provider, kiểm tra UNREGISTERED và queue lỗi. Chỉ thử dịch vụ thật khi có quyền, credential và token thử.
- [ ] **B08.2** So API xuất từ ứng dụng với B01 theo ngữ nghĩa. Kiểm 26 operationId, tên trường, enum, quyền, request/response, status code và header. Bổ sung CHANGELOG khi có thay đổi.
- [ ] **B08.3** Tạo Postman Collection, môi trường mẫu và test tự động theo file 13. Chạy lại hai lượt với ID khác. Chạy build sạch và integration test trên Oracle.
- [ ] **B08.4** Dùng README từ checkout sạch trên môi trường thử. So log, tệp cấu hình, kết quả export để bảo đảm không chứa secret. Tổng hợp các ca chưa qua và hướng dẫn tái hiện.

**Bàn giao** — JAR, hợp đồng đã đối chiếu, collection, mẫu cấu hình, README, test report và biên bản mức sẵn sàng.

**Kiểm tra** — Q01–Q35 bắt buộc. Q36 chỉ khi đủ điều kiện. FCM thật thiếu thì báo riêng, không ghi đã gửi thật.

## Quy tắc khi chuyển mốc

- Sau mỗi mốc ghi tên file, thay đổi, lệnh và exit code, số test pass/fail/skip, mode, revision và điểm chưa kiểm chứng. Sử dụng mẫu trong [prompt](./14-PROMPT-BE.md).
- Không sửa test kỳ vọng chỉ để khớp kết quả sai. Mỗi sự cố có ca tái hiện tối thiểu trước khi sửa. Chạy lại ca đó và những ca trên cùng giao dịch.
- Khi chạm dữ liệu ngoài schema thử, thay đổi API phá tương thích hoặc cần quyền dịch vụ ngoài, giữ nguyên phần đó, nêu điều kiện cụ thể và tiếp tục các phần an toàn.
- Không gộp nhánh chính, tự deploy, gửi tài liệu hoặc cấp tài khoản cho bên khác khi chưa được giao việc đó.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
