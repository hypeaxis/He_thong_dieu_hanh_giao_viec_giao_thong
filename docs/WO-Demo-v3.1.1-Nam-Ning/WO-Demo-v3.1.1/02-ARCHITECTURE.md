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

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
