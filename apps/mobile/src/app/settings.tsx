import { useState } from 'react';
import { ActivityIndicator, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { DeviceWarning } from '../DeviceWarning';
import { deviceName, useSession, type DeviceState } from '../session';
import { c, radius } from '../theme';

const DEVICE_TEXT: Record<DeviceState, string> = {
  idle: 'Chưa đăng ký',
  registering: 'Đang đăng ký…',
  registered: 'Đã đăng ký',
  failed: 'Chưa đăng ký được',
  stale: 'Có đăng ký mới hơn',
};

/** Nút cài đặt ở Việc của tôi: tài khoản, tên máy, cảnh báo thông báo, đăng xuất (đặc tả, mục app FT) */
export default function SettingsScreen() {
  const { user, device, logout } = useSession();
  const [busy, setBusy] = useState(false); // chờ máy chủ gỡ máy, tối đa 8 giây
  const field = (label: string, value: string) => (
    <View style={s.field}>
      <Text style={s.label}>{label}</Text>
      <Text style={s.value}>{value}</Text>
    </View>
  );
  return (
    <ScrollView contentContainerStyle={s.content}>
      <DeviceWarning />
      <View style={s.card}>
        <Text style={s.h2} accessibilityRole="header">Tài khoản</Text>
        {field('Họ tên', user?.fullName ?? '')}
        {field('Tên đăng nhập', user?.username ?? '')}
        {!!user?.phone && field('Số điện thoại', user.phone)}
      </View>
      <View style={s.card}>
        <Text style={s.h2} accessibilityRole="header">Máy này</Text>
        {field('Tên máy', deviceName)}
        {field('Đăng ký máy', DEVICE_TEXT[device])}
      </View>
      <Pressable style={[s.button, busy && s.dim]} disabled={busy} onPress={() => (setBusy(true), void logout())} accessibilityRole="button" accessibilityState={{ disabled: busy, busy }}>
        {busy && <ActivityIndicator color={c.danger} />}
        <Text style={s.buttonText}>{busy ? 'Đang đăng xuất…' : 'Đăng xuất'}</Text>
      </Pressable>
      <Text style={s.note}>Đăng xuất sẽ xóa mô tả và ảnh chưa nộp trên máy này.</Text>
    </ScrollView>
  );
}

const s = StyleSheet.create({
  content: { gap: 12, paddingVertical: 16 },
  card: { marginHorizontal: 16, backgroundColor: c.surface, borderRadius: radius.card, padding: 16, gap: 10 },
  h2: { fontSize: 17, fontWeight: '600', color: c.text },
  field: { flexDirection: 'row', gap: 12 },
  label: { width: 120, color: c.textSubtle },
  value: { flex: 1, color: c.text },
  button: { marginHorizontal: 16, minHeight: 48, flexDirection: 'row', gap: 8, alignItems: 'center', justifyContent: 'center', borderRadius: radius.xl, borderWidth: 1, borderColor: c.danger, backgroundColor: c.surface },
  buttonText: { color: c.danger, fontSize: 16, fontWeight: '600' },
  dim: { opacity: 0.6 },
  note: { marginHorizontal: 16, color: c.textSubtle, textAlign: 'center' },
});
