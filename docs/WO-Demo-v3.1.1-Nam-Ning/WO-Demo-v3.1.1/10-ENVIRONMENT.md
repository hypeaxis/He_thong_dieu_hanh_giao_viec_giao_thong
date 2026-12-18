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

[Mục lục](./00-README.md) · [API](./04-API-CONTRACT.md) · [Giao việc](./12-AI-PROMPTS.md)
