import { Stack } from 'expo-router';
import { StatusBar } from 'expo-status-bar';
import { SessionProvider, useSession } from '../session';
import { c } from '../theme';

function Routes() {
  const { user } = useSession();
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
      {/* Chưa đăng nhập chỉ vào được màn đăng nhập; có phiên FT thì vào việc */}
      <Stack.Protected guard={!user}>
        <Stack.Screen name="index" options={{ title: 'Đăng nhập', headerShown: false }} />
      </Stack.Protected>
      <Stack.Protected guard={!!user}>
        <Stack.Screen name="jobs/index" options={{ title: 'Việc của tôi' }} />
        <Stack.Screen name="jobs/[id]" options={{ title: 'Chi tiết việc' }} />
      </Stack.Protected>
    </Stack>
  );
}

export default function RootLayout() {
  return (
    <SessionProvider>
      <Routes />
      <StatusBar style="dark" />
    </SessionProvider>
  );
}
