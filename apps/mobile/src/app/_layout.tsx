import { KeyboardAvoidingView } from 'react-native';
import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { PushBridge } from '../push/PushBridge';
import { SessionProvider, useSession } from '../session';
import { c } from '../theme';

function Routes() {
  const { user, ready } = useSession();
  // Chờ đọc phiên đã lưu, không chớp màn đăng nhập khi mở lại app
  if (!ready) return null;
  return (
    // Mẫu ePass: đầu trang trắng, tiêu đề ở giữa, nút quay lại màu cam
    <Stack
      screenOptions={{
        headerTitleAlign: 'center',
        headerTintColor: c.brandText,
        headerTitleStyle: { color: c.text, fontWeight: '600' },
        headerShadowVisible: false,
        contentStyle: { backgroundColor: c.bg },
      }}
    >
      {/* Màn đăng nhập không khóa: có phiên thì tự chuyển sang /jobs (xem index.tsx). Khóa nó thì lúc mở lại app với
          phiên đã lưu, Expo Router hiện /jobs tại chỗ mà không điều hướng thật, useFocusEffect không chạy */}
      <Stack.Screen name="index" options={{ title: 'Đăng nhập', headerShown: false }} />
      <Stack.Protected guard={!!user}>
        <Stack.Screen name="jobs/index" options={{ title: 'Việc của tôi' }} />
        <Stack.Screen name="jobs/[id]" options={{ title: 'Chi tiết việc' }} />
        <Stack.Screen name="jobs/[id]/complete" options={{ title: 'Hoàn thành' }} />
        <Stack.Screen name="settings" options={{ title: 'Cài đặt' }} />
      </Stack.Protected>
    </Stack>
  );
}

export default function RootLayout() {
  return (
    <SessionProvider>
      {/* Android vẽ tràn viền nên adjustResize không co màn hình, bàn phím che nút gửi. Bọc cả màn (kể cả đầu trang) để không phải tính bù chiều cao */}
      <KeyboardAvoidingView behavior="padding" style={{ flex: 1 }}>
        <Routes />
      </KeyboardAvoidingView>
      <PushBridge />
      <StatusBar style="dark" />
    </SessionProvider>
  );
}
