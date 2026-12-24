// Cấu hình native cho bản demo, chạy lúc prebuild. Đổi file này phải prebuild và build lại.
const { AndroidConfig, withAndroidManifest, withMainActivity, withMainApplication } = require('expo/config-plugins');
// Cùng mã kênh với kênh mặc định của FCM
const CHANNEL_ID = require('../firebase.json')['react-native'].messaging_android_notification_channel_id;

// Kênh mặc định của FCM (Miscellaneous) không bật thông báo lên màn hình. Kênh phải có trước khi thông báo tới,
// nên tạo ở native ngay lần mở app đầu tiên; Android giữ kênh cả khi app đã đóng.
const withChannel = (config) =>
  withMainApplication(config, (c) => {
    if (c.modResults.contents.includes(CHANNEL_ID)) return c;
    const anchor = 'super.onCreate()\n';
    const src = c.modResults.contents.replaceAll('\r\n', '\n');
    if (!src.includes(anchor)) throw new Error('with-demo-android: không tìm thấy super.onCreate() trong MainApplication');
    c.modResults.contents = src.replace(
      anchor,
      `${anchor}    if (android.os.Build.VERSION.SDK_INT >= 26) {
      getSystemService(android.app.NotificationManager::class.java).createNotificationChannel(
        android.app.NotificationChannel("${CHANNEL_ID}", "Giao việc", android.app.NotificationManager.IMPORTANCE_HIGH)
      )
    }
`,
    );
    return c;
  });

// Android giết app chạy nền nhưng còn giữ trong đa nhiệm: chạm thông báo thì MainActivity được dựng lại với intent cũ,
// intent của thông báo tới qua onNewIntent trước khi React sẵn sàng nên bị bỏ. Lưu lại để getInitialNotification đọc được.
const withNotificationIntent = (config) =>
  withMainActivity(config, (c) => {
    if (c.modResults.contents.includes('setIntent(intent)')) return c;
    const anchor = 'class MainActivity : ReactActivity() {\n';
    const src = c.modResults.contents.replaceAll('\r\n', '\n');
    if (!src.includes(anchor)) throw new Error('with-demo-android: không tìm thấy class MainActivity');
    c.modResults.contents = src.replace(
      anchor,
      `${anchor}  override fun onNewIntent(intent: android.content.Intent) {
    setIntent(intent)
    super.onNewIntent(intent)
  }

`,
    );
    return c;
  });

// shortcut: bản release mặc định chặn http; demo gọi backend và MinIO qua http trong mạng nội bộ. Có HTTPS thì bỏ dòng này.
const withHttp = (config) =>
  withAndroidManifest(config, (c) => {
    AndroidConfig.Manifest.getMainApplicationOrThrow(c.modResults).$['android:usesCleartextTraffic'] = 'true';
    return c;
  });

module.exports = (config) => withHttp(withNotificationIntent(withChannel(config)));
