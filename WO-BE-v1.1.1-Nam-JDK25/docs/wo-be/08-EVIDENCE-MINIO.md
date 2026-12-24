# 08 · Cấp URL, xác minh và lưu bằng chứng

B05 có hai đường độc lập. T10 chỉ chữ phải chạy được ngay cả khi MinIO hoặc Redis đang lỗi. Khi có ảnh, chỉ chấp nhận những object do T09 cấp cho đúng người và đúng lượt.

## 1. Kiểu dữ liệu và cổng tích hợp

| Thành phần | Trách nhiệm |
|---|---|
| EvidenceService.issue | Xác thực FT, kiểm tra từng file, tạo phiếu cấp và ký PUT |
| UploadGrantStore | Lưu và đọc grant Redis có TTL, không lưu mật khẩu hoặc URL ký |
| ObjectStore | Ký PUT/GET, đọc metadata, đọc có giới hạn, lưu bản cố định và dọn riêng bản chưa được tham chiếu |
| EvidenceService.prepare | Kiểm tra key và nội dung bên ngoài transaction ghi WO |
| TicketCommandService.complete | Khóa WO, xác nhận lại, chèn một WoEvidence và S08 rồi chờ CD |
| EvidenceQueryService | Lọc quyền, ký URL đọc mới trên T03, giữ dữ liệu chữ khi kho tạm lỗi |

Bucket riêng tư `wo-demo`. Endpoint truy cập nội bộ và endpoint dùng trong chữ ký được cấu hình riêng. Giữ nguyên host, cổng, đường dẫn và header đã ký cho đến khi gửi. Không dùng presigned URL làm giá trị lưu trong DB.

## 2. T09 — xin link tải lên

1. Đọc WO, yêu cầu đúng FT, IN_PROGRESS và đúng expectedVersion. Nhận 1–5 file. MIME chỉ `image/jpeg` hoặc `image/png`. Kích thước từng file từ 1 đến 5.242.880 byte. Kiểm tra cả danh sách trước khi phát hành.
2. Với từng file sinh UUID ngẫu nhiên. Tạo `tmp/{ticketId}/{assignmentNo}/{ftUserId}/{uuid}.jpg` hoặc .png. Từ chối trường thừa như filename, width, height bằng 400 BAD_REQUEST. Không cấp quyền ghi prefix cuối.
3. Lưu `wo:upload:{uuid}` tối đa 600 giây trong Redis, giá trị là snapshot bên dưới. Ký PUT cho đúng key và MIME với hạn 600 giây. Nếu phát hành một phần thất bại, thu hồi các grant vừa tạo, không trả mảng thiếu. Không ghi WO_EVENTS, không tăng version.
4. Từ kết quả T09, bên thử gửi PUT với dữ liệu nhị phân và headers đúng từng URL. Không gửi Authorization của WO tới kho. Thứ tự uploads trùng thứ tự files. Không giả định PUT thành công chỉ vì T09 thành công.

```json
{"ticketId":101,"assignmentNo":1,"ftUserId":31,"objectKey":"tmp/101/1/31/7c81ba22-c8fd-4a2f-b9f8-817a35f98ff9.jpg","contentType":"image/jpeg","sizeBytes":183210,"expiresAt":"2026-12-17T02:15:00Z"}
```

## 3. T10 — chuẩn bị không giữ khóa, sau đó commit

**Trước khi đọc ảnh** — Chuẩn hóa description, imageKeys. Tối đa 2.000 ký tự sau trim và 5 key, vượt giới hạn trả 422. Cả hai rỗng trả 422 EVIDENCE_REQUIRED. Nếu chỉ chữ hợp lệ, bỏ qua mọi truy cập grant và object. Nếu gửi key, không được tự bỏ key lỗi. Kiểm tra quyền, version và trạng thái trước I/O.

**Xác minh** — Chỉ nhận tối đa 5 key khác nhau, định dạng T09, không nhận URL, đường dẫn tương đối, prefix khác hoặc key từ lượt trước. Tìm grant bằng UUID, so khớp toàn bộ key và chủ thể, thời hạn, lượt và WO. Thiếu grant hoặc đã hết hạn là 422 INVALID_IMAGE. Redis không truy cập được khi cần kiểm tra là 503 STORAGE_UNAVAILABLE.

**Cố định bằng chứng** — Đọc từng object theo luồng với giới hạn tối đa kích thước khai báo cộng một byte. Kiểm tra số byte đúng, định dạng thực JPEG/PNG, khả năng giải mã, kích thước ảnh hợp lý. T10 đọc kích thước thực từ header định dạng ảnh trước khi giải mã đầy đủ. Dùng số nguyên 64 bit để tính rộng × cao. Mỗi cạnh phải dương, tích tối đa 20.000.000 kể cả khi byte hợp lệ. Vượt ngưỡng trả 422 INVALID_IMAGE ở imageKeys. T09 chỉ nhận contentType và sizeBytes cho mỗi tệp. Không tin đuôi tệp hoặc Content-Type. Với mỗi lần xử lý sinh batchId riêng và lưu đúng dữ liệu đã kiểm tra sang `final/{ticketId}/{assignmentNo}/{batchId}/{uuid}.jpg` hoặc .png. Không cấp PUT cho final. Kiểm tra lại metadata bản cuối.

**Giao dịch ngắn** — Khóa lại WO, kiểm tra owner, expectedVersion, IN_PROGRESS, assignmentNo và không có WoEvidence cho lượt đó. Chèn một evidence chứa description và mảng key final. Ghi S08. Commit. Sau commit thu hồi grant và dọn tmp theo kiểu best effort. Ảnh gốc có thể bị ghi lại bằng URL còn hạn, vì vậy bản đã duyệt chỉ tham chiếu final. Xem [ngữ nghĩa của URL ký S3](https://docs.aws.amazon.com/AmazonS3/latest/userguide/using-presigned-url.html) và kiểm chứng trên MinIO mục tiêu.

**Lịch sử T03** — Sau khi lọc quyền, xếp evidence theo assignmentNo giảm dần. Với lượt n, nối REASSIGNED của cùng WO có assignmentNo n+1 để lấy reworkReason và reworkedAt, thiếu thì cả hai null. Chỉ ký GET cho ảnh thuộc tập được trả. CD và ADMIN có thể đối chiếu mọi lượt. FT phải còn là chủ và chỉ được cấp ảnh, nội dung nộp do chính mình tạo. Không đưa mô tả hoặc key ảnh vào WO_EVENTS. Kiểm tra lại quyền khi đọc lại T03 sau 409.

**Phục hồi** — Nếu transaction thua xung đột, chỉ dọn batchId thất bại khi chắc chắn không được DB tham chiếu. Nếu chưa rõ commit do mất kết nối, tra T03 và WO_EVIDENCES trước khi dọn. Không xóa theo prefix của cả WO. Grant lỗi tạm có thể xin lại. Không cho phép URL GET cũ vượt qua thời hạn 600 giây nhờ cache dịch vụ.

**N01 xen giữa PUT và T10** — Trả 409 VERSION_CONFLICT khi version đã cũ và FT vẫn có quyền. Không sinh S08 hay giữ bản evidence mới. App tải lại T03 và xác nhận đúng FT, đúng lượt, IN_PROGRESS trước khi xin link mới, PUT lại và nộp lại. Nếu đang xác minh ảnh mà grant biến mất do lệnh khác đã nộp, kiểm tra lại quyền và version trước khi kết luận INVALID_IMAGE để không che lỗi 404 hoặc 409. Xem Q18, Q28.

## 4. Kết quả bắt buộc

| Ca | HTTP dự kiến | Tác động |
|---|---|---|
| Chỉ mô tả hợp lệ | 200 | Một evidence với image_keys là [] |
| Chỉ một ảnh hợp lệ | 200 | description null, một key final |
| Cả hai hợp lệ | 200 | Một evidence, hai thành phần |
| Chỉ khoảng trắng và [] | 422 EVIDENCE_REQUIRED | Không đổi version, trạng thái hoặc event |
| Một ảnh sai trong số nhiều ảnh, có cả chữ | 422 INVALID_IMAGE | Không nộp một phần |
| FT khác truy cập WO | 404 NOT_FOUND | Không cấp URL, không lộ version |
| T10 cũ sau khi tái giao cho cùng FT | 409 VERSION_CONFLICT | Không dùng lại ảnh hoặc lượt trước |
| Chữ hợp lệ, Redis hoặc MinIO ngừng | 200 nếu phần Oracle hoạt động | Không cố gọi kho ảnh |
| T03 không ký được GET | 200 | Giữ key, getUrl và expiresAt null, errorCode STORAGE_UNAVAILABLE |

T03 cấp GET tối đa 10 phút chỉ cho người còn quyền. URL đã phát hành vẫn có thể dùng tới lúc hết hạn. Không in URL còn hiệu lực vào báo cáo. Khi cần ảnh thử, dùng file JPEG/PNG vô hại, lấy đúng byte count từ tệp thật theo [file 13](./13-POSTMAN-FLOWS.md).

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
