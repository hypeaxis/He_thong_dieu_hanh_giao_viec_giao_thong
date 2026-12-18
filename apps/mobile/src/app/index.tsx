import { useState } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, Text, TextInput, View } from 'react-native';
import { router } from 'expo-router';
import { ApiError, FIXTURE_PASSWORD } from '@wo/shared';
import { DATA_MODE } from '../config';
import { useSession } from '../session';

export default function LoginScreen() {
  const { login } = useSession();
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState<string>();
  const [busy, setBusy] = useState(false);

  async function submit() {
    setBusy(true);
    setError(undefined);
    try {
      const u = await login(username.trim(), password);
      if (u.role !== 'FT') setError('App chỉ dành cho FT. ADMIN và CD dùng web quản trị.');
      else router.replace('/jobs');
    } catch (e) {
      setError(e instanceof ApiError && e.status === 401 ? 'Sai tài khoản hoặc mật khẩu.' : 'Không kết nối được máy chủ. Thử lại.');
    } finally {
      setBusy(false);
    }
  }

  return (
    <View style={s.page}>
      <Text style={s.h1}>Giao việc WO</Text>
      <TextInput style={s.input} placeholder="Tài khoản" autoCapitalize="none" autoCorrect={false} value={username} onChangeText={setUsername} accessibilityLabel="Tài khoản" />
      <TextInput style={s.input} placeholder="Mật khẩu" secureTextEntry value={password} onChangeText={setPassword} onSubmitEditing={submit} accessibilityLabel="Mật khẩu" />
      {error && <Text style={s.error} accessibilityRole="alert">{error}</Text>}
      <Pressable style={[s.button, (busy || !username || !password) && s.disabled]} disabled={busy || !username || !password} onPress={submit} accessibilityRole="button">
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={s.buttonText}>Đăng nhập</Text>}
      </Pressable>
      {DATA_MODE === 'FIXTURE' && <Text style={s.muted}>Dữ liệu mẫu: ft.a hoặc ft.b, mật khẩu {FIXTURE_PASSWORD}.</Text>}
    </View>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, justifyContent: 'center', padding: 24, gap: 12, backgroundColor: '#fff' },
  h1: { fontSize: 24, fontWeight: 'bold', marginBottom: 12 },
  input: { borderWidth: 1, borderColor: '#ccc', borderRadius: 8, padding: 12, fontSize: 16 },
  button: { backgroundColor: '#1565c0', borderRadius: 8, padding: 14, alignItems: 'center', minHeight: 48 },
  disabled: { opacity: 0.5 },
  buttonText: { color: '#fff', fontSize: 16, fontWeight: 'bold' },
  error: { color: '#c62828' },
  muted: { color: '#666' },
});
