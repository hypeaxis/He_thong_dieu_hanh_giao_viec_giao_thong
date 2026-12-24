# 02 · Cấu trúc dự án Java, Maven và bản đồ lớp

**Chọn một Spring Boot application duy nhất, package chia theo lớp.** Một transaction Oracle có thể bao trùm WO, alarm, evidence và event. Không cần broker, dịch vụ riêng cho scheduler hay Redis làm nơi quyết định trạng thái.

## 1. Bộ công cụ WO-BE

Dùng project Maven hiện tại. Dùng Java 25, compile release 25, Jar, Properties và parent `org.springframework.boot:spring-boot-starter-parent:4.2.1`. Giữ wrapper do Initializr sinh (mẫu đã kiểm dùng Maven 3.10.2). Giữ BOM của Boot. Không ghép dependency của Boot 3 vào dự án.

| Nhóm | Kiểm tra trong pom.xml |
|---|---|
| Starter chính | Prefix `org.springframework.boot:spring-boot-starter-` với webmvc, validation, data-jpa, flyway, security, security-oauth2-resource-server, data-redis, actuator. Dùng Nimbus cho JWT. Health chỉ phơi giới hạn. |
| Oracle | `com.oracle.database.jdbc:ojdbc17` runtime và `org.flywaydb:flyway-database-oracle`. Cả hai có trong mẫu Initializr. Kiểm driver, flyway-core và module Oracle trong dependency tree. Không thêm driver thứ hai. |
| Phát triển | Giữ Lombok và khai báo annotation processor do Initializr tạo. DevTools và Docker Compose Support chỉ phục vụ phát triển. Quản lý Compose bằng CLI như file 10. |
| AI 1 thêm cho OpenAPI | `org.springdoc:springdoc-openapi-starter-webmvc-ui:3.3.0` là bản đề xuất cần kiểm với [ma trận tương thích](https://springdoc.org/faq.html). Dùng chế độ OpenAPI 3.0, kiểm artifact B01 3.0.3 và parity runtime, nhất là oneOf T05. |
| AI 1 thêm cho ảnh | `io.minio:minio:9.0.4` đề xuất. IT kiểm endpoint LAN, PUT, GET, metadata và chốt ảnh. |
| AI 1 thêm cho push | `com.google.firebase:firebase-admin:9.12.0` đề xuất. Chỉ khởi tạo client thật khi PUSH_PROVIDER=FCM và có cấu hình. Không thêm Google GenAI. |

**Kiểm thử** — Giữ các starter test chuyên biệt scope test do Initializr tạo cho webmvc, validation, security, security-oauth2-resource-server, data-jpa, data-redis, flyway và actuator (hậu tố -test). Kiểm JUnit Jupiter, AssertJ, Mockito, MockMvc và spring-security-test có hiệu lực trước khi bổ sung. Theo API Boot 4, Jakarta và Jackson 3. Kiểm lại bind kiểu dữ liệu, trường thừa, null, enum, timestamp, JWT và mapping lỗi. Không ép toàn bộ SDK phụ thuộc Jackson 2 sang Jackson 3. Cấu hình Surefire cho *Test, Failsafe cho *IT ở integration-test và verify trong Maven profile it. Bật Spring profile it cho IT và báo lỗi nếu không có IT. Phân tách context test cần Oracle khỏi unit, không bỏ kiểm tra khởi động.

**B02** — Chạy wrapper -version, help:effective-pom, dependency:tree và compile. Xác minh từng phiên bản tại [Maven Central](https://repo.maven.apache.org/maven2/) và [Spring Initializr](https://start.spring.io/). Kiểm xung đột Jackson, OkHttp, Netty, gRPC và Lombok. Ba SDK ngoài Boot chưa được build chung. Nếu không resolve, kiểm mirror, BOM và bản vá tương thích, ghi lý do và test lại. Không đổi major, tắt TLS hoặc dùng bản SNAPSHOT của framework để vượt lỗi.

## 2. Bố cục dự kiến

Repo D:\EPASS\work-order-backend có groupId com.paul, artifactId work-order-backend, main class com.paul.work_order_backend.WorkOrderBackendApplication. Giữ nguyên tên này. Mọi đường dẫn bên dưới tính từ thư mục chứa pom.xml.

```text
pom.xml    mvnw    mvnw.cmd    .mvn/wrapper/
src/main/java/com/paul/work_order_backend/
  WorkOrderBackendApplication.java
  controller/
  service/      alarm/ dashboard/ device/ evidence/ history/ identity/ push/ schedule/ ticket/
  dto/          alarm/ dashboard/ device/ evidence/ history/ identity/ schedule/ ticket/
  entity/
  repository/
  integration/  push/ storage/
  config/  common/  security/
src/main/resources/
  application.properties  application-demo.properties  application-it.properties
  db/migration/
src/test/java/com/paul/work_order_backend/
  concurrency/ contract/ evidence/ history/ identity/ infra/ push/ schedule/ security/ support/ ticket/ workflow/
contracts/
  openapi.yaml  CHANGELOG.md  fixtures/  postman/
infra/
  compose.yaml  .env.example  README.md
docs/wo-be/   docs/PROGRESS.md
README.md     compose.yaml
```

Dùng infra/compose.yaml làm cấu hình hạ tầng theo kế hoạch. Kiểm tra compose.yaml gốc riêng, không chạy đồng thời. infra/.env là cấu hình cục bộ ngoài Git.

Chia theo lớp ở ngoài cùng. Riêng `service` và `dto` chia tiếp theo chức năng vì có nhiều file. Thư mục test vẫn chia theo chức năng hoặc loại kiểm thử.

| Package | Chứa gì |
|---|---|
| `controller` | Mọi Controller của 26 API |
| `service/<chức năng>` | Use case, giao dịch, tác vụ nền, StateMachine và mapper |
| `dto/<chức năng>` | Request và response của API |
| `entity` | Entity JPA và enum nghiệp vụ |
| `repository` | Repository Spring Data |
| `integration/storage` | MinIO và phiếu tải ảnh trong Redis |
| `integration/push` | FCM, bộ ghi MOCK và các kiểu dữ liệu của thông báo |
| `config`, `common`, `security` | Phần dùng chung, xem mục 3 |

Chỉ tạo package có nội dung. DTO bất biến dạng Java record, ánh xạ rõ trường, tránh tự sinh toString chứa credential. Controller không mở transaction, không truy cập repository hay SDK trực tiếp.

## 3. Trách nhiệm theo chức năng

Cột đầu là chức năng, không phải đường dẫn package, trừ config, common và security. Lớp nằm ở đâu thì xem bảng ở mục 2.

| Chức năng | Lớp và phương thức chính | Giới hạn trách nhiệm |
|---|---|---|
| config | ClockConfig, AppProperties, ExecutorConfig, OpenApiConfig | Kiểm tra cấu hình khi khởi động, UTC Clock, queue hữu hạn, không đọc env tùy tiện trong domain |
| common | ApiError, FieldErrorDto, PageDto, ApiExceptionHandler, TraceIdFilter | Một định dạng lỗi, traceId do server sinh, phân trang, không trả SQL |
| security | SecurityConfig, JwtService, JwtAuthenticationFilter, ActorResolver, SecurityErrorHandlers | Kiểm tra chữ ký JWT, actor đang hoạt động, 401/403 đồng nhất |
| identity | AuthController A01–A02, UserController A03–A04, AuthService, UserService, AppUserRepository | Xác thực, lọc user theo quyền, ủy quyền gỡ liên kết cho DeviceService |
| history | FtHistoryController A09, HistoryQueryService | Đọc theo trang từ sự kiện và WO, ghép lượt theo [09](./09-ALARMS-SCHEDULES.md), không thêm bảng |
| device | DeviceController A05–A08, DeviceService, UserDeviceRepository | So sánh registrationSeq dưới khóa trước khi chuyển chủ, thu hồi đúng bindingId và gửi thử |
| ticket | TicketController T01–T08, T11, TicketQueryService, TicketCommandService, TicketStateMachine, TicketMapper | Chỉ StateMachine đổi trạng thái. QueryService đọc T02/T03 và kiểm tra quyền |
| evidence | EvidenceController T09–T10, EvidenceService, UploadGrantStore, ObjectStore, MinioObjectStore | Cấp quyền tạm, kiểm file trước khi gọi TicketCommandService.complete |
| alarm | AlarmController N01, AlarmIngressService, AlarmTxService | Chỉ demo/it, khóa nguồn và WO, tạo hoặc gắn alarm, nâng ưu tiên |
| schedule | ScheduleController L01–L04, ScheduleService, ScheduleScanner, ScheduleTickService | Tách trigger và giao dịch từng lịch. Gọi cùng dịch vụ tạo WO |
| dashboard | DashboardController D01, SummaryQueryService | Đếm thống nhất bằng một truy vấn, không tải toàn bộ WO vào Java |
| push | PushIntent, PushListener, PushDispatcher, PushGateway, RecordingPushGateway, FcmPushGateway | Nhận sau commit, lọc đích hiện hành và gửi hoặc ghi nhận MOCK |

**Chiều phụ thuộc** — Controller gọi service. Service gọi repository hoặc cổng tích hợp. StateMachine nhận WO đã khóa, actor, action, dữ liệu chuyển và thời điểm, trả sự kiện cùng ý định gửi. Không gọi SDK trong StateMachine. ScheduleService gọi cùng lệnh tạo và giao nội bộ như T01 với actor SYSTEM bị giới hạn theo file 05. HistoryQueryService chỉ đọc.

## 4. Tiêu chuẩn tối thiểu trước khi tiếp tục B03

- [ ] Maven Wrapper báo Java 25. Compile, test khung và chạy profile demo thành công.
- [ ] Một persistence unit Oracle. Flyway chạy trước Hibernate, `ddl-auto=validate`, `open-in-view=false`. Chọn đủ isolation để khóa ghi, dùng READ COMMITTED với khóa rõ ràng ở [file 07](./07-TRANSACTIONS.md).
- [ ] Profile demo với PUSH_PROVIDER=MOCK khởi động được khi hoàn toàn không có khóa Google. Phần cấu hình FCM không bị khởi tạo sớm.
- [ ] Swagger và tài liệu JSON chỉ bật trong profile demo/it. Không trả thông tin cấu hình qua actuator. Tách endpoint kỹ thuật khỏi 26 operation nghiệp vụ.
- [ ] Đã có smoke test đọc một dòng từ Oracle, Redis ping, stat bucket riêng tư và xác minh các secret không bị commit.

---

[Điểm bắt đầu](./00-START-HERE.md) · [Danh sách công việc](./11-IMPLEMENTATION.md) · [Kiểm thử](./12-TEST-PLAN.md)
