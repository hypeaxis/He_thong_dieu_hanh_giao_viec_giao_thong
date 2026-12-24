import { useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { Redirect } from 'expo-router';
import { ApiError, FIXTURE_PASSWORD } from '@wo/shared';
import { DATA_MODE } from '../config';
import { useSession } from '../session';
import { c, radius } from '../theme';

export default function LoginScreen() {
  const { login, notice, user } = useSession();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError(undefined);
    try {
      const u = await login(username.trim(), password);
      // FT: phiên đổi thì <Redirect> bên dưới đưa sang /jobs
      if (u.role !== 'FT') setError('App chỉ dành cho FT. ADMIN và CD dùng web quản trị.');
    } catch (e) {
      // 422: tên hoặc mật khẩu sai độ dài, chắc chắn không phải tài khoản thật
      setError(e instanceof ApiError && [401, 422].includes(e.status) ? 'Sai tài khoản hoặc mật khẩu.' : 'Không kết nối được máy chủ. Thử lại.');
    } finally {
      setBusy(false);
    }
  }

  // Đã có phiên FT (đăng nhập xong hoặc khôi phục khi mở lại app) thì vào danh sách việc
  if (user) return <Redirect href="/jobs" />;

  const disabled = busy || !username || !password;
  // Mẫu ePass: nền dải cam phủ màn hình, thẻ trắng bo 24 ở giữa
  return (
    <View style={s.page}>
      <ScrollView contentContainerStyle={s.center} keyboardShouldPersistTaps="handled">
        <View style={s.card}>
          <Text style={s.wordmark}>Giao việc WO</Text>
          <Text style={s.h1} accessibilityRole="header">Đăng nhập</Text>
          <Text style={s.label}>Tài khoản</Text>
          <TextInput style={s.input} autoCapitalize="none" autoCorrect={false} value={username} onChangeText={setUsername} accessibilityLabel="Tài khoản" />
          <Text style={s.label}>Mật khẩu</Text>
          <TextInput style={s.input} secureTextEntry value={password} onChangeText={setPassword} onSubmitEditing={submit} accessibilityLabel="Mật khẩu" />
          {error && <Text style={s.error} accessibilityRole="alert">{error}</Text>}
          {notice && !error && <Text style={s.error} accessibilityRole="alert">{notice}</Text>}
          <Pressable style={({ pressed }) => [s.button, pressed && s.pressed, disabled && s.disabled]} disabled={disabled} onPress={submit} accessibilityRole="button" accessibilityState={{ disabled, busy }}>
            {busy ? <ActivityIndicator color="#fff" /> : <Text style={[s.buttonText, disabled && s.disabledText]}>Đăng nhập</Text>}
          </Pressable>
          {DATA_MODE === 'FIXTURE' && <Text style={s.muted}>Dữ liệu mẫu: ft.a, ft.b hoặc ft.d, mật khẩu {FIXTURE_PASSWORD}.</Text>}
        </View>
      </ScrollView>
    </View>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, backgroundImage: c.brandGradient },
  center: { flexGrow: 1, justifyContent: 'center', padding: 20 },
  card: { gap: 16, backgroundColor: c.surface, borderRadius: radius.sheet, padding: 24, borderWidth: 1, borderColor: c.border },
  wordmark: { fontSize: 22, fontWeight: '700', color: c.brandText, textAlign: 'center' },
  h1: { fontSize: 24, fontWeight: '500', color: c.text, textAlign: 'center' },
  label: { fontSize: 14, color: c.textSubtle, marginBottom: -10 },
  input: { borderWidth: 1, borderColor: c.borderInput, borderRadius: radius.md, paddingHorizontal: 14, minHeight: 48, fontSize: 16, color: c.text },
  button: { backgroundColor: c.brandText, borderRadius: radius.xl, minHeight: 48, alignItems: 'center', justifyContent: 'center' },
  pressed: { backgroundColor: c.brandTextStrong },
  disabled: { backgroundColor: c.disabledBg },
  buttonText: { color: '#fff', fontSize: 18, fontWeight: '500' },
  disabledText: { color: c.disabledText },
  error: { color: c.danger },
  muted: { color: c.textSubtle },
});
