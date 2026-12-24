# 12 · Test plan Backend · 35 ca bắt buộc và 1 ca FCM có điều kiện

Danh sách **chưa chạy**. Dùng mã Q riêng cho BE. Mã E ở kế hoạch chung dành cho tích hợp, không suy ra kết quả E từ Q cùng số. Xem [file 11](./11-IMPLEMENTATION.md) để chia phần kiểm tra theo mốc.

## 1. Bố trí kiểm thử

| Tầng | Lớp gợi ý | Cách chạy và trách nhiệm |
|---|---|---|
| Thuần Java | TicketStateMachineTest, HistoryDurationTest, ScheduleCalculatorTest | JUnit tham số hóa. Không gọi mạng. Chạy mỗi lần sửa luật. |
| HTTP | AuthApiTest, TicketApiTest, ApiErrorTest | MockMvc với filter bảo mật, test mapping và lỗi. Không tắt security chỉ để trả 200. |
| Oracle | OracleMigrationIT, WoConcurrencyIT, SourceReplayIT, ScheduleIT | Schema WO_IT, transaction thật. Không thay bằng H2. |
| Tệp và grant | EvidenceStorageIT | Redis và MinIO riêng. Dùng file thử nhỏ và ca lỗi rõ ràng. |
| Gửi | PushPolicyTest, PushAfterCommitIT, FcmGatewayTest | RecordingGateway cho MOCK, gateway stub cho FCM. Bắt riêng truy vấn trước và sau commit. |
| Hợp đồng | OpenApiParityIT và collection | So docs runtime với artifact B01, kiểm tra ví dụ, chạy lại chuỗi [file 13](./13-POSTMAN-FLOWS.md). |

Đặt lớp dưới `src/test/java/com/paul/work_order_backend/` theo module. `.\mvnw.cmd clean test` chạy unit và HTTP độc lập. `.\mvnw.cmd -Pit clean verify` chạy thêm IT. Bắt buộc lưu cả số test bị skip. Q36 chạy riêng với cấu hình FCM thử, không mặc định gửi thật trong CI.

## 2. Dữ liệu và cách đếm

- Tạo `runId` riêng cho mỗi đợt, ví dụ `R01`. Mỗi ca dùng cặp ID riêng như `R01-Q15-A`. Chỉ tái sử dụng ID trong ca kiểm tra lặp. Dùng trạm BTS_HN_01, POWER_FAIL, MAJOR, alarm A1 và A2.
- Bốn phiên độc lập admin.demo, cd.demo, ft.a, ft.b. Mỗi FT một thiết bị hoạt động ở điều kiện chuẩn, thêm máy phụ chỉ trong ca yêu cầu. Ghi nhận ID thực, không dựa vào số mẫu.
- **F1** — CD tạo tay chưa giao, hạn sau giờ tạo 2 giờ. **F2** — giao A, không gửi lại hạn. **F3** — A nhận. **F4** — A nộp mô tả “Đã đo điện áp”, chờ duyệt. Mỗi lần cần trạng thái này hãy tạo dữ liệu riêng, không ép trạng thái bằng sửa DB.
- Chụp số liệu trước và sau theo từng ticketId. Xem T03 bằng CD, A09 theo ngày giao nếu có lượt, đối chiếu log đã che token. Phân biệt số lệnh tạo push và số máy đích. Dùng schema thử tách biệt và integration test để đối chiếu ràng buộc hoặc rollback.

## 3. Ca kiểm thử Backend

### Hợp đồng, phiên và thiết bị

| Mã | Thao tác | Kết quả cần thấy |
|---|---|---|
| Q01 | Kiểm tra preflight khi ghép web. So B01 với 26 mã của file 04 và OpenAPI runtime demo/it. Kiểm tra path, method, operationId, DTO và mã lỗi. Thử mã nguồn dạng chuỗi 00042, ID nội bộ là số, T03 kèm page và sort | 9 A, 11 T, 1 N, 1 D, 4 L. Đúng 26 thao tác, không có route đã hoãn, ví dụ hợp lệ khớp schema, không mất số 0 đầu. T03 có query phân trang trả 400 |
| Q02 | Tạo schema thử trống, chạy migration, seed, khởi động lần hai | 7 bảng nghiệp vụ, 4 tài khoản mẫu, 1 lịch mẫu, không thêm bản trùng. Mất kết nối Engine phải báo BLOCKED |
| Q03 | Đăng nhập bốn tài khoản thử, sai mật khẩu, thiếu JWT, FT gọi D01, CD gọi A04, ADMIN gọi T11 | Đúng phiên, sai thông tin hoặc thiếu JWT trả 401, gọi sai vai trò trả 403. Không lộ hash hoặc token người khác |
| Q04 | ADMIN tạo FT C, tạo trùng. C gọi A01, A05 có registrationSeq mới. ADMIN dùng A06 theo user.id, A08, A07, A08 theo id dòng | 201 rồi 409 khi tạo user. Thiết bị đúng chủ, 202 trước gỡ, 204 khi gỡ, 409 sau gỡ. Không lộ token |
| Q05 | A trên X số 10, A số 11 chậm, B trên X số 12 tới trước. Thử nhánh chi tiết bên dưới và gỡ một trong hai máy của B | Chỉ B giữ X, A02 cũ không gỡ B. Sau khi có WO thử đúng mọi đích, máy gỡ không còn được nhắm |

**Q05 · Kiểm tra theo từng mốc**

- B03 dùng deviceId mới cho ca riêng. Gửi A05 thiếu hoặc null registrationSeq, 0, số âm và 10^15, phải trả 422. Thử chuỗi số, boolean và 1.5 phải trả 400. Tạo mốc 10 rồi cho 12 commit trước 11. Cả 11 và 12 phát lại đều trả 409 STALE_DEVICE_REGISTRATION, currentVersion null. Không đổi chủ, token hoặc binding B. Thử lại với token của một máy khác trên request cũ để chắc chắn không làm mất liên kết đó.
- A02 với cặp cũ trả 204, A06 vẫn cho thấy B. A07 gỡ đúng dòng. Sau restart, gửi số 12 vẫn bị chặn, số 13 hợp lệ cho phiên hiện tại được cấp binding mới. Thử cả hai thứ tự với hai connection riêng. Nếu 11 đến trước 12, cả hai có thể thành công nhưng chủ cuối phải là B.
- B04 kiểm tra giao WO cho A và B, dùng MOCK để đếm đích ở từng nhánh. Thử B có hai máy, gỡ một và giao việc mới. Không trộn kết quả này với Q36.

### Vòng đời và bằng chứng

| Mã | Thao tác | Kết quả cần thấy |
|---|---|---|
| Q06 | Thử T01 thiếu hạn, hạn đã qua, sau đó tạo F1 và tạo tay có FT. Lặp khóa cùng nội dung rồi đổi nội dung giữ khóa | Hai lần đầu 422, không tạo WO. F1 có S01. WO có FT có S01, S02 và một push. Retry 200 cùng ID. Nội dung đổi trả 409, không thêm WO |
| Q07 | Hai yêu cầu CD độc lập dùng cùng version giao F1 cho A và B. FT thắng từ chối có lý do. CD giao lại | Chỉ một S02 ban đầu, bên thua 409. S04 xóa FT, về WAITING_CD. Lần giao mới tăng lượt |
| Q08 | B xem và thao tác trên F2 của A, lọc ftUserId của A, thử xin URL. Sau khi A trả việc, mở lại WO bằng A | Chi tiết và thao tác ngoài phạm vi trả 404, danh sách không lộ WO và không cấp URL. Không thay đổi lịch sử |
| Q09 | A nhận F2, pause không lý do, pause có lý do, complete khi PAUSED, resume, gửi lại version cũ | S05, lỗi 422, S06, lỗi 409, S07, lỗi 409. Lỗi không sinh bản ghi hay push |
| Q10 | Tạo bốn F3 riêng. Chỉ chữ, chỉ một ảnh đã PUT, cả hai, chuỗi trắng kèm [] | Ba ca đầu có đúng một bằng chứng và S08 mỗi WO. Ca cuối gọi T10 trực tiếp trả 422, vẫn IN_PROGRESS |
| Q11 | Thử 6 ảnh, quá byte, MIME sai, key lặp, sai chủ hoặc lượt. Dùng ảnh JPEG hợp lệ dưới 5 MiB có 5000 × 4000 và 6000 × 4000 pixel trên hai WO | 20.000.000 pixel hợp lệ nếu thỏa điều kiện khác. 24.000.000 pixel bị T10 trả 422 INVALID_IMAGE tại imageKeys, kể cả kèm chữ. Không ghi một phần. T09 từ chối trường thừa width, height bằng 400 |
| Q12 | Để PUT hết hạn, xin lại, tải tệp đúng header. Cho GET hết hạn rồi đọc lại T03. Thử mất mạng sau T10 | Link cũ không dùng được, link mới mở đúng ảnh. Tải lại WO xác nhận kết quả. Không có thêm bằng chứng hoặc push |
| Q13 | CD chọn not_ok thiếu FT hoặc lý do, sau đó giao lại cùng A. Lặp ca với B, thử complete ngay và gửi request cũ | Thiếu trường trả 422. Một S09, một thông báo cho FT đích. Bắt buộc nhận lại. A mất quyền khi chuyển B. Nộp lại tạo bản thứ hai, giữ bản đầu. CD thấy mới trước và lý do đúng lượt. B không thấy ảnh hay mô tả nộp của A |
| Q14 | Trên F4, duyệt hai lần cùng version. Ở ca riêng giả lập lỗi ghi sự kiện bằng test tích hợp | Chỉ một CLOSED và một yêu cầu thông báo. Yêu cầu cũ trả 409. Khi ghi sự kiện lỗi, rollback cả trạng thái và tác dụng liên quan, không phát push |

### Nguồn, lịch và thống kê

| Mã | Thao tác | Kết quả cần thấy |
|---|---|---|
| Q15 | Gửi GNOC/T1, GNOC/T2, NOCPRO/T1 cùng trạm và mã. Đóng GNOC/T1 | Ba WO riêng, chỉ GNOC/T1 là CLOSED. Hai WO kia vẫn WAITING_CD |
| Q16 | Gửi đồng thời hai N01 cùng cặp mới và cùng alarm. Sau khi khóa Redis hết hạn gửi lại. Cho Redis tạm không khả dụng trong test riêng | Một WO, một alarm, một S01, cùng ticketId. Không dựa riêng vào Redis để chống trùng |
| Q17 | CD từ chối một WO. CD duyệt WO khác sau T10. Khởi động lại, phát lại từng ticket với alarm cũ và mới | T10 trước đó luôn PENDING_APPROVAL. Mỗi N01 lặp trả 200 đúng WO cuối. Không tăng alarm, event, version, push |
| Q18 | Cùng ticket gửi A1 MAJOR, A2 CRITICAL, lặp A2 đổi nội dung, A3 WARNING. Thử hai alarm khác ID đến cùng lúc trên ticket mới | P2 v1 → P1 v2 → P1 v2 → P1 v3. Không đổi tiêu đề hay trạng thái. Ca đồng thời chỉ một WO, hai alarm, ưu tiên nặng nhất |
| Q19 | T04 cho ALARM thiếu hạn, quá khứ, rồi tương lai. FT trả. CD giao lại khi quá hạn, thử kèm hạn rồi bỏ. Thử T07 trước nhận rồi T06 → T07 → T08 → T10 → T11 not_ok | Hai hạn đầu 422. Đã có hạn thì gửi lại hạn 422. T07 trước T06 đúng version trả 409 INVALID_STATE. Sau khi nhận, chuỗi hợp lệ giữ nguyên hạn đến hết lượt làm lại |
| Q20 | Hai yêu cầu T11 ok và not_ok hợp lệ cùng version trên F4. Đổi thứ tự giành khóa | Một 200 và một 409, chỉ một S09 hoặc S10, một push, không mất bằng chứng |
| Q21 | L02 thiếu FT, FT sai, thời lượng 0 hoặc 525601, cron sai. Tạo hợp lệ, L03 thiếu trường sửa hoặc sai version, tắt rồi L04 lặp khóa | Lỗi nghiệp vụ 422, version cũ 409. L04 trả 201 rồi 200 cùng ID, scheduledAt null. WAITING_FT v2, S01 và S02 SYSTEM, hạn từ giờ tạo, một ASSIGNED |
| Q22 | Lịch thật hai worker, bù ba mốc và L04 đồng thời. Thử riêng FT bị khóa sau lưu, chỉ thiếu token, PATCH chỉ tắt | Một WO tự sinh cho mốc cũ nhất, L04 có WO riêng. Hạn = giờ sinh + thời lượng. FT bị khóa thì WAITING_CD v1, lý do đúng, không push, tắt được. Thiếu token vẫn giao và ghi NO_TARGET |
| Q23 | So D01 với T02 trên dữ liệu có đủ trạng thái, có và chưa có hạn. Thử từng bộ lọc, trang rỗng và sắp xếp | Tổng từng nhóm khớp, cdQueue đúng, không hạn không quá hạn, chỉ trả WO theo quyền |

### Push, quyền và giao dịch

| Mã | Thao tác | Kết quả cần thấy |
|---|---|---|
| Q24 | A05 hai token MOCK trên hai bản cài, mỗi bản dùng registrationSeq riêng. A08 theo từng ID dòng, A07 rồi A08 lại | Đúng một đích mỗi lần thử, 202 RECORDED. Sau gỡ trả 409. Không ghi sự kiện WO |
| Q25 | Thực hiện chuỗi 12 bước theo file 13. Dùng một máy giả cho mỗi FT | Đúng ASSIGNED A, ASSIGNED B, REASSIGNED B, CLOSED B. Có 12 event, 2 evidence, 3 lượt. Không tính lệnh TEST |
| Q26 | Dùng stub trả UNREGISTERED sau khi đổi binding. Thử lại khi token chưa đổi. Cho queue đầy | Không vô hiệu token mới. Token hiện hành lỗi thì gỡ đúng liên kết. A08 chưa nhận lệnh trả 503. WO đã commit vẫn giữ nguyên |
| Q27 | Hai T01 đồng thời cùng header và payload. Chạy lại với payload khác. Sau đó ép lỗi ghi S02 khi tạo có FT | Một 201 và một 200, cùng ID. Payload khác 409. Lỗi S02 rollback cả S01 và không phát push |
| Q28 | Hai T10 chạm cùng WO và version, một lượt. Cho một request bị chậm sau khi chuẩn bị ảnh | Chính xác một 200, một 409, một bản evidence, một S08. Bản thắng vẫn đọc được sau khi dọn file tạm |
| Q29 | Cho Redis hoặc kho ảnh ngừng ở môi trường thử riêng. T10 chỉ chữ, T10 kèm ảnh, T03 thiếu link ký | Chữ vẫn qua. Dịch vụ kiểm ảnh không khả dụng trả 503. Khi ký GET lỗi, T03 vẫn 200 với errorCode tại từng ảnh |
| Q30 | Sau T10 thành công, ghi lại lên tmp bằng URL PUT còn hạn, đọc ảnh final qua T03 | Nội dung ảnh đã chốt không đổi. Không cấp URL ghi final. Nếu URL tmp hết hạn, cấp lại ở ca thử mới |
| Q31 | Sinh ma trận hành động, trạng thái và actor. Thử tất cả phép chuyển ngoài S01–S10 | Từ chối với đúng 403/404/409, không thêm event. Thiếu lý do trong trạng thái hợp lệ trả 422 |
| Q32 | Gọi thiếu JWT, token hết hạn, sai issuer, user tắt, username trùng, gửi thuộc tính thừa và ID không hợp lệ | 401 cho xác thực lỗi, 409 trùng tên, 400 cho cấu trúc sai. Không leak stack trace, mật khẩu, token hoặc version ngoài quyền |
| Q33 | A09 theo bộ dữ liệu dưới bảng. Gọi bằng CD, ADMIN rồi FT. Thử sai ngày, FT đã khóa và ID không phải FT | Đúng nhóm, lượt, thời gian và trách nhiệm. Không lọc nhầm theo chủ hiện tại. Không trả bằng chứng |
| Q34 | Cố định now, thêm WO hạn trước, đúng bằng, sau now, không hạn, quá hạn đã đóng, quá hạn đã từ chối. Thêm một PAUSED quá hạn | Chỉ phiếu mở đã qua hạn và PAUSED đã qua hạn được tính. Tổng D01 bằng T02 khi lọc cùng điều kiện |
| Q35 | Khởi động lại sau hai lượt thử với ID mới. Đọc lại lịch sử FT, alarm và hạn. Kiểm tra mẫu môi trường và file export | Dữ liệu còn nguyên. Seed không nhân đôi. Không có token, secret, URL ký thật hoặc mật khẩu trong bản bàn giao |
| Q36 | Có credential và token thử được phép dùng. Bật FCM và thực hiện duy nhất A08 để kiểm tra kết nối | Có kết quả nhà cung cấp và traceId sau 202. Thiếu điều kiện ghi BLOCKED. Không cần Q36 để tuyên bố đạt phạm vi MOCK |

**Nhánh bắt buộc Q18 và Q28 · N01 xen sau PUT, cùng dữ liệu với E25**

1. Tạo một ALARM bằng N01 với alarm A1. Giao kèm hạn, FT nhận. Lưu version V và assignmentNo. Gọi T09 và PUT thành công.
2. Gửi A2 khác externalAlarmId trên chính ticket này, nhận version V+1, vẫn IN_PROGRESS. T10 với V trả 409 VERSION_CONFLICT. Không có evidence, COMPLETED hoặc push mới.
3. Đọc T03, kiểm tra cùng FT, cùng lượt. Xác nhận lại, xin URL mới, PUT và T10 ở V+1. Chỉ một S08 và một evidence, PENDING_APPROVAL ở V+2. Chạy trên WO riêng để không làm lệch chuỗi 12 event.

**Q33 · Chạy đủ các nhánh sau**

- A từ chối vẫn có dòng, có lý do và thời gian xử lý null. B nhận hai lượt trên cùng WO như file 09. Phải được một dòng, hai lượt tăng dần, 1.020 giây, một lần bị trả, bao gồm thời gian pause và loại khoảng chờ duyệt.
- Đổi đích làm lại sang C ở dữ liệu riêng. B có 600 giây, một lần bị trả. C có 420 giây, không bị trả. A09 của B vẫn truy vấn được khi B đã bị khóa.
- Giao đúng 00:00 ngày from, 23:59:59 ngày to, 00:00 ngày sau to. Chỉ lấy hai lượt đầu. Kết quả nộp hoặc bị trả ngày sau vẫn tính cho lượt cũ. Thêm WO cùng giờ giao, size=1, kiểm tra thứ tự ID giảm và total số nhóm.
- CD, ADMIN trả 200. FT trả 403. ID lạ hoặc của CD trả 404. Thiếu hoặc sai định dạng ngày trả 400, from > to trả 422. Không dùng giao diện quản lý tài khoản để giả định có API khóa FT, tạo trạng thái bằng fixture riêng trong test.


## 4. Làm thử đồng thời có thể lặp lại

1. Dùng dữ liệu mới cho từng phép thử. Commit fixture trước khi mở hai worker để cả hai nhìn thấy cùng dòng. Không bao toàn bộ test bằng một transaction tự rollback.
2. Hai worker dùng hai connection độc lập và cùng chờ một barrier ngay trước khi gọi service. Dùng CountDownLatch hoặc CyclicBarrier, không chỉ đặt thời gian ngủ. Ghi timestamp bắt đầu, HTTP hoặc exception và traceId từng bên.
3. Đặt timeout chờ hữu hạn. Nếu test timeout, báo FAIL hoặc lỗi môi trường kèm thông tin khóa. Không đếm timeout thay cho 409. Để kiểm tra Q20, lặp cả hai thứ tự giành khóa.
4. Kiểm tra trạng thái bằng transaction thứ ba sau commit. Với xử lý push bất đồng bộ, chờ có điều kiện tối đa 5 giây trên recorder thử. Ghi số sự kiện trước/sau và exact recipient. Lặp ít nhất 10 vòng cho Q07, Q16, Q20, Q27, Q28 với dữ liệu độc lập.
5. Chỉ tiêm lỗi qua test configuration nằm trong src/test. Không phát hành endpoint gây lỗi. Không ngắt dịch vụ dùng chung để test mất mạng.

## 5. Biên bản theo từng ca

```text
runId / Qxx / revision / profile / mode / thời gian UTC
Điều kiện trước / ticketId / externalTicketId / assignmentNo / version trước
HTTP hoặc lệnh / response đã che dữ liệu / version sau
Số WO / alarm / evidence / event / push trước và sau
Kỳ vọng / thực tế / PASS hoặc FAIL hoặc BLOCKED hoặc NOT_RUN
Đường dẫn bằng chứng / lỗi cần sửa / kết quả kiểm tra lại
```

**Đạt Backend MOCK** khi Q01–Q35 đều có bằng chứng, build và IT qua, không còn lỗi sai quyền, mất bằng chứng, tạo trùng hoặc sai trạng thái. Không cộng Q36 vào tỷ lệ này. Nếu thiếu hạ tầng Oracle hay MinIO, ghi rõ ca bị chặn và không báo đã đạt trọn bộ.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
