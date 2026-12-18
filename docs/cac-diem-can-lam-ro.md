# Các điểm cần làm rõ: Hệ thống giao việc WO

17/12/2026 · Phụ trách: ning

Có 30 điểm, chia 4 nhóm; 17 điểm đã chốt. Những gì ghi trong ghi chú họp ban đầu, sơ đồ luồng WO và bộ stack được coi là đã chốt; mọi điểm khác là giả định, và bản đặc tả demo đang làm theo giả định đó. Khi nhóm trả lời khác giả định thì sửa đặc tả, rồi đổi Trạng thái sang Đã chốt.

## Luồng nghiệp vụ theo sơ đồ WO

| # | Câu hỏi | Giả định trong demo | Trạng thái |
| --- | --- | --- | --- |
| 1 | Thanh rẽ nhánh (fork) sau “yes” của CD không có thanh hợp, nên “Giao cho FT” chạy 2 lần. Ý là Tiếp nhận rồi mới Giao, hay CD được giao thẳng? | Đã chốt theo sơ đồ WO: CD tiếp nhận rồi giao cho FT; trên web là một thao tác Tiếp nhận và giao FT | Đã chốt |
| 2 | Đóng việc (bước Hoàn thành) có bắt buộc bằng chứng không? | Đã chốt theo ghi chú họp: phải có mô tả hoặc hình ảnh | Đã chốt |
| 3 | Bên xác nhận kết thúc là người hay AI? Ghi chú họp: chưa xác nhận, tùy đầu việc và nguồn gây ra cảnh báo. Sơ đồ WO vẽ CD phê duyệt đóng. | Đã chốt cho demo: CD xác nhận mọi WO; quy tắc theo đầu việc, nguồn và AI để sau | Đã chốt |
| 4 | Tạm dừng có cần lý do, giới hạn thời gian không? Thời gian tạm dừng có tính vào KPI không? | Đã chốt: bắt buộc lý do; không giới hạn; chưa tính KPI | Đã chốt |
| 5 | FT không tiếp nhận cũng không từ chối, hoặc CD chưa xử lý WO quá lâu thì sao? Có nhắc lại hay chuyển cấp không? | Đã chốt: chưa xử lý, vì nhắc lại hay chuyển cấp cần con người xác nhận; cách xử lý tính sau | Đã chốt |
| 6 | Từ chối (cả CD và FT) có bắt buộc lý do không? | Đã chốt: bắt buộc | Đã chốt |
| 7 | CD không duyệt thì giao lại đúng FT cũ, hay được chọn FT khác? | Hiện chưa có câu trả lời rõ ràng. Demo tạm cho CD chọn, mặc định là FT cũ | Chưa trả lời |
| 8 | FT từ chối, WO về lại CD: lúc này CD có được từ chối luôn WO không? | Đã chốt theo sơ đồ WO: có, nhánh “no” của CD dẫn tới Từ chối | Đã chốt |
| 9 | WO định kỳ vào hàng chờ CD như WO khác, hay giao thẳng cho FT đã cài sẵn? | Đã chốt: giao thẳng cho FT cài sẵn trong lịch, vì chưa có quy tắc chia ca và thời gian ca trực | Đã chốt |
| 24 | Hạn xử lý của WO lấy từ đâu? | Đã chốt: cấp trên cài cho từng WO, kể cả WO do hệ thống gửi, vì chưa có AI hay bộ quy tắc riêng. Demo: CD nhập khi tạo hoặc giao WO; WO định kỳ lấy thời hạn cài trong lịch | Đã chốt |
| 25 | Thời gian tạm dừng có được trừ khỏi hạn xử lý không? | Đã chốt: không trừ | Đã chốt |
| 28 | “Cấp trên” cài hạn xử lý là CD hay một vai trò quản lý khác? | Đã trả lời: cấp trên là người có quyền cao hơn CD, một vai trò chưa có trong demo. Demo vẫn theo giả định: CD cài hạn cho WO tay và WO từ cảnh báo; người tạo lịch cài thời hạn cho WO định kỳ. Giai đoạn sau cần thêm vai trò cấp trên và quyền cài hạn. | Đã chốt |
| 30 | App của FT có ô đếm việc “Sắp tới hạn”: còn bao lâu thì tính là sắp tới hạn (cố định hay theo mức ưu tiên)? | Tạm tính 24 giờ cho mọi mức ưu tiên. API hiện chưa có bộ lọc này; cần đề xuất Nam thêm vào hợp đồng (ví dụ lọc WO có hạn trước một mốc giờ) | Chưa trả lời |

## Tích hợp với hệ thống nguồn

| # | Câu hỏi | Giả định trong demo | Trạng thái |
| --- | --- | --- | --- |
| 10 | WO thật từ GNOC, NOCPRO, QLCTKT đến qua đâu (API, webhook, hàng đợi tin nhắn, đọc cơ sở dữ liệu)? Dữ liệu gửi sang gồm những trường nào? | Không nối thật; màn hình mô phỏng gọi `POST /alarms` | Chưa trả lời |
| 11 | Có cần báo trạng thái WO ngược về hệ thống nguồn không (“đóng được ticket ID từ trên giao diện xuống”)? Nếu có, qua API nào? | Demo không báo ngược; lưu sẵn mã WO bên nguồn để làm sau. Team kỹ thuật đề xuất mô phỏng đóng ngược trên màn hình Mô phỏng; chưa đưa vào vì ghi chú họp xếp mục này vào giai đoạn sau | Chưa trả lời |
| 12 | Mã WO dùng mã của hệ thống nguồn hay hệ thống mình tự sinh? | Tự sinh mã dạng WO-000101, lưu kèm hệ thống nguồn và mã ticket bên nguồn (hợp đồng v1.1.1) | Chưa trả lời |
| 13 | Mức độ cảnh báo của từng hệ thống quy đổi sang mức ưu tiên P1–P4 thế nào? | Bảng tạm: CRITICAL (nghiêm trọng) P1, MAJOR (cao) P2, MINOR (trung bình) P3, WARNING (thấp) P4 | Chưa trả lời |
| 23 | Hệ thống nguồn gửi sang là cảnh báo hay WO đã tạo sẵn? Sơ đồ WO vẽ “Tạo WO” ở làn System. Nếu là WO thì bảng Alarm và việc gộp cảnh báo trùng có thể bỏ. | Nguồn gửi bản tin có mã ticket và mã cảnh báo bên nguồn; mỗi mã ticket ứng với một WO, cảnh báo cùng ticket gắn vào WO đó (hợp đồng v1.1.1, mục C01). Nếu nguồn thật chỉ có cảnh báo thô, phải chốt cách xác định ticket với chủ nguồn trước khi nối | Chưa trả lời |
| 29 | Cảnh báo trùng đến khi WO cũ chưa kết thúc: WO ở trạng thái nào thì vẫn gắn vào (kể cả Chờ phê duyệt?), và có nâng mức ưu tiên khi cảnh báo mới nặng hơn không? | Theo hợp đồng v1.1.1 (C01): xét trùng theo hệ thống nguồn và mã ticket bên nguồn, không theo mã cảnh báo và đối tượng. Cảnh báo mới cùng ticket gắn vào WO chưa kết thúc, kể cả Chờ phê duyệt, và nâng mức ưu tiên nếu nặng hơn. Cảnh báo hiện trong danh sách cảnh báo của WO, không tạo dòng lịch sử đổi trạng thái. Gửi sau khi WO đã kết thúc thì trả WO cũ, không tạo WO mới | Chưa trả lời |

## Công nghệ, hạ tầng và phân công

| # | Câu hỏi | Giả định trong demo | Trạng thái |
| --- | --- | --- | --- |
| 14 | Backend viết bằng Java hay Node.js? | Đã chốt theo góp ý của team kỹ thuật: Java Spring Boot | Đã chốt |
| 15 | Cơ sở dữ liệu là Oracle hay PostgreSQL? | Đã chốt theo góp ý của team kỹ thuật: Oracle | Đã chốt |
| 16 | Demo trên Android, iOS hay cả hai? | Đã chốt: 2 máy Android thật; iOS để sau | Đã chốt |
| 17 | Ai làm app React Native? | Đã chốt: ning làm app, bằng Expo development build và TypeScript | Đã chốt |
| 18 | Server, Redis và MinIO chạy ở đâu cho demo? Điện thoại demo có vào được mạng đó không? | Một máy cá nhân chạy backend, Oracle, Redis và MinIO bằng Docker Compose, cùng Wi-Fi với 2 điện thoại (file 10 của gói v3.1.1). Cần địa chỉ LAN của máy đó để ký link MinIO, và địa chỉ web (giao thức và cổng) gửi Nam | Chưa trả lời |
| 27 | Tài khoản Apple Developer và cách cài app iOS (TestFlight hay development build)? | Đã chốt: không cần cho demo vì chỉ làm Android | Đã chốt |
| 31 | Tên package Android chính thức của app FT là gì? Ai giữ quyền dự án Firebase? | Tạm dùng com.wodemo.dev để thử thông báo đẩy sớm. Đổi tên trước khi phát hành thì phải đăng ký lại app trong Firebase, thay google-services.json và build lại | Chưa trả lời |

## Thuật ngữ và giai đoạn sau

| # | Câu hỏi | Giả định trong demo | Trạng thái |
| --- | --- | --- | --- |
| 19 | CD là viết tắt của gì? | Đã trả lời: CD là bộ phận điều phối (nhận WO, giao FT, phê duyệt đóng). Tên đầy đủ của chữ viết tắt chưa xác nhận. | Đã chốt |
| 20 | “Tự mở rộng thiết kế thêm module cho bài toán”: cụ thể là module nào? | Ngoài phạm vi demo. Đây là các module yêu cầu thêm về sau; hiện chưa có yêu cầu cụ thể. | Chưa trả lời |
| 21 | Tiêu chí đánh giá FT và hàm tính KPI gồm những chỉ số nào? | Chưa có quy tắc và hàm tính rõ ràng; ngoài phạm vi demo. Đã chốt một yêu cầu: ghi thời gian hoàn thành vào lịch sử làm việc của FT, demo phải có. | Chưa trả lời |
| 22 | “Ưu tiên yếu tố AI dần cho xử lý quyết định”: AI quyết định những gì, ở bước nào? | Các bước AI quyết định chưa được chốt; ngoài phạm vi demo. | Chưa trả lời |

Bản đặc tả demo dùng các giả định trên: [Đặc tả demo](dac-ta-demo.md)
