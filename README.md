# wo-demo

Web quản trị (Next.js) và app FT (Expo, React Native) cho demo giao việc WO.
Đặc tả: [docs/dac-ta-demo.md](docs/dac-ta-demo.md). Hợp đồng API: [04-API-CONTRACT.md](docs/WO-Demo-v3.1.1-Nam-Ning/WO-Demo-v3.1.1/04-API-CONTRACT.md) v1.1.1.

| Thư mục | Nội dung |
| --- | --- |
| `apps/web` | Web quản trị cho ADMIN và CD |
| `apps/mobile` | App FT, Expo development build, chỉ Android; route trong `src/app` (Expo Router) |
| `packages/shared` | Kiểu dữ liệu, 26 thao tác (`operations.ts`), client REST, bảng chuyển trạng thái, dữ liệu mẫu |

```
npm install        # chạy ở thư mục gốc
npm run web        # http://localhost:3000
npm run mobile     # Metro cho dev build
npm test           # hàm thuần: node --test; màn hình web: vitest + jsdom với dữ liệu mẫu (apps/web/test)
```

Thêm thư viện cho app: `cd apps/mobile && npx expo install <gói>`. React được ghim 19.3.0 bằng `overrides` ở `package.json` gốc vì React Native 0.88 cần đúng bản đó; web dùng chung bản này.

## Đã làm tới đâu so với kế hoạch v3.1.1

| Phần | Tình trạng |
| --- | --- |
| Web W01–W07, gồm thêm CD/FT (A04) | Có đủ màn. Buổi demo 25/12/2026 chỉ dùng luồng tạo tay; W04, W05, W07 và A04 làm sau đó, đã thử qua trình duyệt với backend thật (`nam/BE` f060f28) cùng ngày |
| App M01–M05, màn Cài đặt | Có đủ |
| App: ô đếm "Sắp tới hạn" | Chưa làm: chờ chốt ngưỡng (câu #30) và bộ lọc trong hợp đồng API |

## Dữ liệu mẫu hay backend thật

Không có backend giả riêng. Client trong `packages/shared` nhận một transport: `createFixtureTransport()` (kho trong bộ nhớ, theo hợp đồng v1.1.1) hoặc `fetchTransport(baseUrl)` (backend của Nam).

| Biến | Giá trị |
| --- | --- |
| `NEXT_PUBLIC_DATA_MODE`, `EXPO_PUBLIC_DATA_MODE` | `FIXTURE` (mặc định) hoặc `HTTP` |
| `NEXT_PUBLIC_API_BASE_URL` | Mặc định `http://localhost:8080` |
| `EXPO_PUBLIC_API_BASE_URL` | Bản release: địa chỉ `https://`. Bản debug: được dùng IP LAN, ví dụ `http://192.168.1.20:8080` |
| `EXPO_PUBLIC_PUSH_PROVIDER` | `MOCK` (mặc định) hoặc `FCM`; đổi giá trị phải build lại bản native |

Chạy với backend thật (nhánh `nam/BE`, cổng 8080): đặt hai biến `…_DATA_MODE=HTTP` và `…_API_BASE_URL` trong `apps/web/.env.local`, `apps/mobile/.env.local` rồi khởi động lại web và Metro. Mở web bằng đúng `http://localhost:3000` (backend chỉ cho nguồn này). Điện thoại cắm USB thì dùng `http://127.0.0.1:8080` và `adb reverse` cho cổng 8081, 8080, 9000 (MinIO, để tải ảnh).

Tài khoản mẫu ở chế độ FIXTURE: `admin.demo`, `cd.demo` (web), `ft.a`, `ft.b`, `ft.d` (app), mật khẩu `fixture-pass-1`. Dữ liệu mẫu chỉ sống trong bộ nhớ: tải lại trang web hay mở lại app là về trạng thái đầu. Kết quả chạy FIXTURE không tính là đã ghép với backend.

Web giữ JWT trong bộ nhớ của tab (W01, file 07): tải lại trang thì đăng nhập lại.

## Build Android (development build)

Đã thử trên Windows với JDK 25, Gradle 9.4.1 và máy ảo Android 16 (bản MOCK, chế độ FIXTURE).

1. Trong `apps/mobile`: `npx expo prebuild --platform android` (thư mục `android/` sinh ra, không commit). Prebuild xóa `android/local.properties`; tạo lại file với `sdk.dir=C:/Users/<tên>/AppData/Local/Android/Sdk` (và `cmake.dir=...cmake/3.31.6` nếu gặp lỗi 260 ký tự).
2. Windows cần CMake 3.31.6 trong Android SDK (`sdkmanager "cmake;3.31.6"`): ninja của CMake 3.22.1 mặc định không đọc được đường dẫn dài hơn 260 ký tự, build hỏng ở `buildCMakeDebug`.
3. `cd android` rồi `.\gradlew assembleDebug -Pandroid.cmakeVersion=3.31.6` (thêm `-PreactNativeArchitectures=x86_64` khi chỉ cần chạy máy ảo cho nhanh). Lần đầu mất khoảng 30 phút vì tải NDK, SDK và thư viện.
4. `adb install -r app\build\outputs\apk\debug\app-debug.apk`, chạy Metro bằng `npx expo start --dev-client`, máy ảo dùng `adb reverse tcp:8081 tcp:8081`.

Chỉ cần build lại APK khi đổi gói có mã native hoặc plugin trong `app.json`, ví dụ ngày 2 thêm `expo-crypto`, `expo-device`, `expo-image-picker`, `expo-image-manipulator`. Đổi code JS thì Metro tự nạp, không cần build.

Bản MOCK không gắn mã native Firebase: `app.config.js` bỏ plugin, `react-native.config.js` bỏ autolinking.

### Bản release để demo

Bản dev khi mở lại có thể dừng ở màn chọn máy chủ của Expo và cần Metro đang chạy. Demo thì dùng bản release: JS nằm sẵn trong APK, chạm thông báo là vào thẳng app.

1. Đặt `apps/mobile/.env.local` trước khi build: địa chỉ API và chế độ FCM/MOCK được gắn cứng vào APK, đổi thì phải build lại.
2. Trong `apps/mobile`: `npx expo prebuild --platform android --no-clean` (giữ `local.properties` và phần đã build).
3. `cd android` rồi `.\gradlew assembleRelease "-Pandroid.cmakeVersion=3.31.6" -PreactNativeArchitectures=arm64-v8a`.
4. `adb install -r app\build\outputs\apk\release\app-release.apk`. Bản này thay bản dev (cùng package, cùng khóa ký debug), giữ phiên đăng nhập.

`plugins/with-demo-android.js` thêm hai thứ vào bản native: kênh thông báo ưu tiên cao `wo_assignments` (mã kênh khai ở `firebase.json`), và giữ intent của thông báo để chạm vào là mở đúng WO cả khi Android đã giết app chạy nền. `modules/wo-notifications` là module Kotlin nội bộ: xóa thông báo khi đăng xuất và xem kênh có bị tắt không.

Bản release chỉ gọi được `https://` (API và MinIO). Muốn chạy qua `http://` trong mạng LAN hoặc `adb reverse` thì dùng bản debug ở trên.

## Thông báo đẩy (Firebase)

Mặc định app build ở chế độ MOCK, không cần Firebase (`app.config.js` bỏ plugin Firebase khi `EXPO_PUBLIC_PUSH_PROVIDER` khác `FCM`).

Package Android hiện là `com.wodemo.dev`, **tên tạm** cho tới khi chốt tên chính thức (câu #31).
Đổi tên: sửa `android.package` trong `apps/mobile/app.json`, đăng ký lại app trong Firebase, thay `google-services.json`, build và cài lại.

1. Firebase Console: tạo project, thêm app Android với package `com.wodemo.dev`.
2. Tải `google-services.json` về `apps/mobile/` (file này nằm trong `.gitignore`).
3. Build dev có FCM: trong `apps/mobile`, đặt `EXPO_PUBLIC_PUSH_PROVIDER=FCM` rồi `npx expo run:android` (xem mục Build Android ở trên) hoặc `npx eas-cli@latest build --profile development --platform android`.
4. Thử gửi từ Firebase Console (Messaging → tin thử) cần FCM token của máy; app sẽ gửi token này lên backend qua A05 (M02). Thêm dữ liệu `type=ASSIGNED`, `ticketId` để thử bấm thông báo.
