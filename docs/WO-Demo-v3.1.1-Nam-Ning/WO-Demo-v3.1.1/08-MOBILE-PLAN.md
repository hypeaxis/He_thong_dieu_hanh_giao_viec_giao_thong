# 08 · Ning · Kế hoạch React Native trên Android

React Native, TypeScript, Expo development build. Nhà cung cấp nhận thông báo thật là `@react-native-firebase/messaging` cùng `@react-native-firebase/app` theo đặc tả Ning. Chỉ một adapter nhận FCM và điều hướng. Dùng client từ [02](./02-ARCHITECTURE.md), hợp đồng [04](./04-API-CONTRACT.md) và [cấu hình máy](./10-ENVIRONMENT.md).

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

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
