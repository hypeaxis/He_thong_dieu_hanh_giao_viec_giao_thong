# 10 · Môi trường chạy Backend độc lập trên Windows

Dự kiến dùng Spring Boot trên host, Oracle Free, Redis và MinIO trong Docker Compose. Mặc định chỉ truy cập qua loopback. Hai profile Spring `demo` và `it` phải dùng tài nguyên thử riêng. Mọi lệnh dưới đây là hướng dẫn cho giai đoạn thực hiện, chưa tạo hay chạy dự án.

## 1. Kiểm tra đường dẫn trước khi sửa repo

Khi đọc môi trường máy lập tài liệu, `java -version` báo 25, JAVA_HOME trỏ `C:\Program Files\Java\jdk-17` thiếu java.exe. JDK 25.0.4.1 đã có javac, Maven cài sẵn nhận đúng sau khi đặt JAVA_HOME trong phiên. Kiểm tra lại từng lần, không suy ra Docker đã chạy chỉ vì có CLI.

```powershell
Get-Command java,mvn,docker,postman -All -ErrorAction SilentlyContinue
$env:JAVA_HOME
java -version
Test-Path -LiteralPath "$env:JAVA_HOME\bin\javac.exe"
docker context show
docker version
docker compose version
```

Nếu JDK mặc định sai, chọn JDK 25 đã xác minh trong **terminal riêng**. Ưu tiên bản JDK 25 đầy đủ do nhóm quản lý. Dưới đây là đường dẫn ứng viên đã quan sát trên máy hiện tại. Chỉ dùng nếu Maven nhận đúng version, có javac và build thực sự qua.

```powershell
$jdk = 'C:\Program Files\Java\jdk-25.0.4.1'
if (Test-Path -LiteralPath "$jdk\bin\javac.exe") {
    $env:JAVA_HOME = $jdk
    $env:Path = "$jdk\bin" + [IO.Path]::PathSeparator + $env:Path
}
java -version
javac -version
.\mvnw.cmd -version
```

Nếu chưa có Docker Server, kiểm tra trạng thái Docker Desktop, dịch vụ Linux containers và context. Không xóa volume, factory reset, sửa PATH toàn máy hoặc đổi context của người khác để vượt lỗi. Tiếp tục B01, viết kế hoạch ca test và chạy unit test độc lập. Đánh dấu phần tích hợp còn thiếu.

**Khi ghép qua trình duyệt** — Cấu hình danh sách Origin cụ thể trong biến WEB_ALLOWED_ORIGINS. Cho phép preflight OPTIONS với các phương thức thực tế và header Authorization, Content-Type, Idempotency-Key. Kiểm tra trên API và riêng MinIO cho GET, PUT, Content-Type nếu upload từ web. Xác minh origin được phép và origin ngoài danh sách, không thay kiểm tra JWT bằng CORS. Dùng địa chỉ LAN đã thống nhất với Ning trước khi ký URL.

## 2. Nội dung cần có trong infra/compose.yaml

Initializr tạo compose.yaml ở gốc khi chọn Docker Compose Support. Trước lần chạy đầu đối chiếu và hợp nhất cấu hình vào infra/compose.yaml. Không khởi động hai stack, không xóa volume. Đặt `spring.docker.compose.enabled=false` trong application.properties và dùng CLI với file đã chọn. Dùng application-demo.properties, application-it.properties riêng. Giữ tên biến bí mật qua placeholder. Chỉ OpenAPI và Compose tiếp tục dùng YAML.

| Service | Địa chỉ host gợi ý | Kiểm tra sẵn sàng và dữ liệu |
|---|---|---|
| oracle | 127.0.0.1:1521 | [gvenzl/oracle-free:23-slim](https://github.com/gvenzl/oci-oracle-free). Chờ PDB thực sự nhận query `SELECT 1 FROM dual`. Mount volume riêng cho dữ liệu. |
| redis | 127.0.0.1:6379 | Đề xuất Redis 7.4, khóa bản vá hoặc digest đã kiểm tra. Healthcheck PING. Dùng DB index riêng hoặc instance riêng cho it. |
| minio | 127.0.0.1:9000 khi thử cục bộ, thêm địa chỉ LAN của host trên cổng 9000 khi ghép | Kiểm tra health và thao tác ghi đọc bằng credential ít quyền. Volume riêng. Console 9001 chỉ loopback nếu cần. |
| khởi tạo bucket | Chạy một lần, không cần port | Tạo wo-demo và wo-it nếu chưa có, private, credential riêng. Kiểm tra bằng stat và PUT/GET. |

[Kho MinIO](https://github.com/minio/minio#source-only-distribution) mô tả phân phối mã nguồn. Không giả định một tag latest sẽ tải được. Dùng bản nội bộ đã được phép và kiểm tra nguồn gốc, hoặc quy trình build từ nguồn theo hướng dẫn dự án. Lưu commit, tag hoặc digest đã kiểm tra trong README. Nếu chưa có bản phù hợp thì báo BLOCKED phần MinIO thật, không âm thầm thay bằng lưu đĩa.

Tạo hai schema WO_DEMO và WO_IT theo quyền được cấp, không dùng SYS/SYSTEM làm user kết nối nghiệp vụ. Khóa cấu hình test nếu tên schema không khớp WO_IT. Tách namespace Redis, bucket và credential. Không khởi động tiến trình thứ hai trỏ cùng schema đang demo để chạy test phá dữ liệu.

## 3. Danh sách biến môi trường

Tạo `infra/.env.example` và mẫu cấu hình backend chứa tên, placeholder, mô tả bắt buộc. Tệp thật bên ngoài Git. Truyền biến cho tiến trình Maven bằng terminal hoặc cấu hình chạy riêng. Compose đọc --env-file của nó, Spring trên host không tự nhận biến từ container. Không lưu chuỗi bí mật thật vào lịch sử lệnh.

| Biến | Ví dụ hoặc nguồn | Điều kiện |
|---|---|---|
| SPRING_PROFILES_ACTIVE, SERVER_PORT | demo, 8080 | it dùng cổng ngẫu nhiên cho integration test |
| SPRING_DATASOURCE_URL | jdbc:oracle:thin:@//127.0.0.1:1521/FREEPDB1 | Xác nhận đúng tên PDB thực tế |
| SPRING_DATASOURCE_USERNAME, SPRING_DATASOURCE_PASSWORD | WO_DEMO hoặc WO_IT, bí mật riêng | Bắt buộc |
| SPRING_DATA_REDIS_HOST, SPRING_DATA_REDIS_PORT, SPRING_DATA_REDIS_DATABASE | 127.0.0.1, 6379, 0 hoặc 1 | Nếu có mật khẩu dùng SPRING_DATA_REDIS_PASSWORD |
| JWT_SECRET_BASE64, ACCESS_TOKEN_TTL | Khóa riêng, PT8H | Giải mã ít nhất 32 byte. Không để mặc định dùng chung |
| WEB_ALLOWED_ORIGINS | http://localhost:3000 nếu mở web tại đó | Danh sách Origin thực tế ngăn bằng dấu phẩy, gồm giao thức và cổng |
| SEED_ADMIN_PASSWORD, SEED_CD_PASSWORD, SEED_FTA_PASSWORD, SEED_FTB_PASSWORD | Mỗi user một mật khẩu riêng | Chỉ khi seed lần đầu, 12–128 ký tự |
| MINIO_ENDPOINT | http://127.0.0.1:9000 | Kết nối nội bộ backend |
| MINIO_PUBLIC_ENDPOINT | http://127.0.0.1:9000 cho thử cục bộ. Ví dụ LAN http://192.168.1.20:9000 | Thay IP bằng địa chỉ máy chạy MinIO mà cả web và app truy cập được |
| MINIO_BUCKET, MINIO_REGION | wo-demo hoặc wo-it, vùng trùng server | Không đổi host sau khi ký |
| MINIO_ACCESS_KEY, MINIO_SECRET_KEY | Credential ứng dụng | Tách khỏi tài khoản quản trị kho |
| PUSH_PROVIDER | MOCK | Chỉ hai giá trị MOCK, FCM |
| GOOGLE_APPLICATION_CREDENTIALS, FIREBASE_PROJECT_ID | Đường dẫn ngoài repo và project ID | Chỉ khi sử dụng FCM |
| SCHEDULE_ENABLED, SCHEDULE_ZONE | true, Asia/Ho_Chi_Minh | it mặc định false, kích hoạt riêng ca bộ quét |
| DEMO_ALARM_ENABLED | true | Bật N01 cho demo/it, mặc định false ở môi trường khác |

Nếu thử từ máy khác trong cùng Wi-Fi, chọn IP LAN thực tế cho API và MINIO_PUBLIC_ENDPOINT, xác minh bind và phạm vi mạng riêng. Đặt cả port và host trước khi ký, không thay URL sau đó. Không công khai Oracle, Redis hay console. Không cần cấu hình LAN để hoàn tất bài thử nội bộ. Xem [phân giải service trong Compose](https://docs.docker.com/compose/how-tos/networking/).

## 4. Lệnh sau khi có repo và cấu hình

Từ gốc repo sau B02, kiểm tra file Compose, trạng thái phụ thuộc, sau đó chạy backend. Kiểm tra exit code sau từng lệnh, không coi câu lệnh kế tiếp chạy thành công là bằng chứng cho câu trước.

```powershell
docker compose --env-file infra/.env -f infra/compose.yaml config --quiet
docker compose --env-file infra/.env -f infra/compose.yaml up -d
docker compose --env-file infra/.env -f infra/compose.yaml ps
```

Trong terminal backend đã có biến demo, vào thư mục chứa pom.xml.

```powershell
.\mvnw.cmd -version
.\mvnw.cmd dependency:tree
.\mvnw.cmd clean test
.\mvnw.cmd spring-boot:run
```

Đợi Flyway báo đúng V3 cho schema mới hoặc bản nâng cấp theo file 03, Hibernate validate qua và kiểm tra `http://127.0.0.1:8080/v3/api-docs`, `/swagger-ui/index.html`, `/actuator/health` trong phạm vi demo nội bộ. Thử A01 từ Postman. Chỉ khi profile it và biến môi trường thử riêng đã sẵn sàng, chạy `.\mvnw.cmd -Pit clean verify` trong terminal khác. Kiểm tra số lượng, failures, errors và skipped trong cả surefire-reports và failsafe-reports.

Kết thúc bằng cách dừng tiến trình của mình. Dùng `docker compose --env-file infra/.env -f infra/compose.yaml stop` từ gốc repo nếu là stack thử riêng. Không dọn volume mỗi lượt.

## 5. Chuyển sang FCM nếu có quyền

1. Người quản lý Firebase cấp dự án, danh tính server có quyền gửi và token thử hợp lệ qua kênh cấu hình riêng. Không yêu cầu khóa riêng trong chat. [Firebase Admin Java](https://firebase.google.com/docs/admin/setup) hướng dẫn cấu hình danh tính server.
2. Cấu hình project ID, credential và PUSH_PROVIDER=FCM trong môi trường thử. Kiểm tra khởi động thất bại rõ ràng nếu thiếu thông tin, không tự đổi sang MOCK.
3. Chốt project ID và loại FCM registration token với Ning. Không thay bằng Expo token hoặc FID. Thử từ A05 có registrationSeq đến A08 gửi thử khi có quyền và adapter thật. Ghi mã provider đã lọc, không ghi token. Nếu SDK đã chọn không hỗ trợ token theo C09, báo BLOCKED phần FCM và thống nhất thay đổi trước khi ghép. 202 RECORDED ở B03 chỉ là MOCK.
4. Nếu chưa có quyền thì giữ MOCK, chạy adapter bằng stub trong IT. Báo FCM thật BLOCKED riêng, không hạ tiêu chí kiểm thử Oracle hoặc MinIO.

## 6. Bảng chẩn đoán

| Dấu hiệu | Cách khoanh vùng |
|---|---|
| Maven báo JAVA_HOME sai | Kiểm tra java.exe, javac.exe và JDK Maven Wrapper thực sự dùng |
| Docker CLI có nhưng không có Server | Kiểm tra Engine và context. Không dùng log Compose trống làm chứng cứ chạy |
| Oracle từ chối kết nối | Kiểm tra cổng, PDB, trạng thái sẵn sàng, schema và quyền tạo bảng/sequence |
| Flyway báo unsupported database | Đối chiếu module Oracle, flyway-core, JDBC trong dependency tree |
| Link PUT 403 | So host, port, thời gian, region, MIME và header. Không tự sửa chuỗi URL ký |
| 409 khi thao tác hợp lệ | Lấy T03, so version và lịch sử, đặc biệt sau khi có thêm alarm mới |
| 202 nhưng không có log gửi | Kiểm tra mode, binding, queue, rollback và kết quả worker. 202 không chứng minh gọi FCM thành công |

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
