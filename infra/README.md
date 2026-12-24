# Hạ tầng cục bộ WO Backend (`infra/`)

## Thành phần Docker Compose (`infra/compose.yaml`)

| Service | Image đã kiểm chứng | Host Port | Ghi chú |
|---|---|---|---|
| `oracle` | `gvenzl/oracle-free:23-slim` | `127.0.0.1:1521` | Tự tạo 2 schema riêng `WO_DEMO` và `WO_IT` trên `FREEPDB1` qua `infra/oracle/init/01-init-users.sh` |
| `redis` | `redis:7.4-alpine` | `127.0.0.1:6379` | DB 0 cho `demo`, DB 1 cho `it` |
| `minio` | `cgr.dev/chainguard/minio`, ghim digest `sha256:d55f7d1f…4a30b1` | `127.0.0.1:9000` (API), `9001` (Console) | Dùng bản Chainguard vì tag công khai `minio/minio` và `minio/mc` trên Docker Hub không còn khả dụng. Healthcheck: `mc ready local` |
| `minio-init` | `bitnamilegacy/minio-client`, ghim digest `sha256:00dcc4e5…87b511` | Không mở port | Chạy một lần sau khi `minio` healthy. Khởi tạo 2 bucket private `wo-demo` và `wo-it` cùng 2 tài khoản ứng dụng ít quyền (`wo_demo_app`, `wo_it_app`) |

## Cách khởi động

1. Sao chép `infra/.env.example` sang `infra/.env` (đã nằm trong `.gitignore`, **không commit**) và điền mật khẩu/secret cục bộ.
2. Kiểm tra và chạy stack từ gốc repo:
   ```powershell
   docker compose --env-file infra/.env -f infra/compose.yaml config --quiet
   docker compose --env-file infra/.env -f infra/compose.yaml up -d
   docker compose --env-file infra/.env -f infra/compose.yaml ps
   ```
3. Dừng stack (giữ nguyên volume dữ liệu):
   ```powershell
   docker compose --env-file infra/.env -f infra/compose.yaml stop
   ```

Ba service `oracle`, `redis`, `minio` phải báo `healthy`. `minio-init` chạy xong thì thoát với mã 0.

**Không dùng `down -v`**: lệnh đó xóa volume, mất toàn bộ dữ liệu Oracle, Redis và ảnh. **Chạy từ gốc repo, luôn kèm `-f infra/compose.yaml`.**

## Đổi bản MinIO

Hai image MinIO ghim bằng digest nên `up` luôn chạy đúng bản đã kiểm chứng. Khi cần đổi bản: sao lưu dữ liệu, thay digest trong `infra/compose.yaml`, chạy `up -d`, rồi chạy lại toàn bộ IT và Postman.

## Mở MinIO cho máy khác trong mạng riêng (`infra/compose.lan.yaml`)

Mặc định chỉ máy này tải được ảnh. Khi web hoặc app chạy trên máy khác cần PUT, GET ảnh:

1. Xem IP LAN của máy này bằng `ipconfig`, chọn đúng IPv4 của card mạng riêng đang dùng, ví dụ `192.168.1.20`.
2. Điền vào `infra/.env`. Hai biến phải cùng một IP, không dùng `0.0.0.0`:
   ```
   MINIO_LAN_IP=192.168.1.20
   MINIO_PUBLIC_ENDPOINT=http://192.168.1.20:9000
   ```
3. Kiểm tra rồi chạy với cả hai file:
   ```powershell
   docker compose --env-file infra/.env -f infra/compose.yaml -f infra/compose.lan.yaml config --quiet
   docker compose --env-file infra/.env -f infra/compose.yaml -f infra/compose.lan.yaml up -d
   ```
4. Khởi động lại backend để nhận `MINIO_PUBLIC_ENDPOINT` mới. Không sửa host trong URL đã ký, chữ ký sẽ sai.
5. Dùng xong, chạy lại `up -d` chỉ với `infra/compose.yaml` và đổi `MINIO_PUBLIC_ENDPOINT` về `http://127.0.0.1:9000`.

File này chỉ thêm cổng 9000 trên đúng IP đã điền. Oracle, Redis và console MinIO 9001 vẫn chỉ nghe `127.0.0.1`. Tường lửa Windows có thể chặn kết nối từ máy khác. Người giữ máy tự quyết định mở, chỉ cho mạng Private.
