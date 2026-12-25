import { Linking, Pressable, StyleSheet, Text, View } from 'react-native';
import { useSession } from './session';
import { c, radius } from './theme';

/** Cảnh báo máy không nhận được thông báo; không chặn việc. Trống khi máy nhận được bình thường */
export function DeviceWarning() {
  const { device, pushBlocked, retryDevice } = useSession();
  // Đăng ký lỗi: chỉ đăng ký lại khi người dùng bấm (M02, không tự lặp)
  if (device === 'failed' || device === 'stale') {
    return <Warn text={device === 'stale' ? 'Máy này vừa có yêu cầu đăng ký mới hơn.' : 'Chưa đăng ký được máy để nhận thông báo.'} action="Đăng ký lại" onPress={retryDevice} />;
  }
  if (device !== 'registered' || !pushBlocked) return null;
  // Đăng ký được nhưng không có token thì server không gửi gì tới máy này. Bật quyền rồi quay lại app thì tự đăng ký lại
  return pushBlocked === 'permission' ? (
    <Warn text="Thông báo của app hoặc mục “Giao việc” đang tắt, nên máy này sẽ không báo khi có việc mới." action="Mở Cài đặt" onPress={() => void Linking.openSettings()} />
  ) : (
    <Warn text="Máy chưa kết nối được dịch vụ thông báo của Google, nên máy này sẽ không báo khi có việc mới." action="Thử lại" onPress={retryDevice} />
  );
}

function Warn({ text, action, onPress }: { text: string; action: string; onPress: () => void }) {
  return (
    <View style={s.warn} accessibilityRole="alert">
      <Text style={s.text}>{text} Bạn vẫn xem và xử lý việc bình thường.</Text>
      <Pressable onPress={onPress} accessibilityRole="button" hitSlop={8}>
        <Text style={s.link}>{action}</Text>
      </Pressable>
    </View>
  );
}

const s = StyleSheet.create({
  warn: { marginHorizontal: 16, marginTop: 8, padding: 12, gap: 8, borderRadius: radius.md, backgroundColor: c.brandSoft },
  text: { color: c.text },
  link: { color: c.brandText, fontWeight: '500' },
});
