import { useCallback, useState } from 'react';
import { FlatList, Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Link, Stack, useFocusEffect } from 'expo-router';
import { formatDue, isOverdue, SOURCE_LABEL, STATUS_LABEL, type Status, type Wo } from '@wo/shared';
import { useSession } from '../../session';
import { c, radius } from '../../theme';

// Bốn tab theo file 08 mục M02; Đang thực hiện gồm cả Tạm dừng
const TABS: { label: string; status: Status[] }[] = [
  { label: 'Chờ nhận', status: ['WAITING_FT'] },
  { label: 'Đang làm', status: ['IN_PROGRESS', 'PAUSED'] },
  { label: 'Chờ duyệt', status: ['PENDING_APPROVAL'] },
  { label: 'Đã đóng', status: ['CLOSED'] },
];

// M01: đọc T02 theo tab. Kéo làm mới, tải thêm theo total, ô đếm và nhãn "Bị trả lại" thuộc M02.
export default function MyJobsScreen() {
  const { api, user, logout } = useSession();
  const [tab, setTab] = useState(0);
  const [items, setItems] = useState<Wo[]>();
  const [error, setError] = useState<string>();
  const [loading, setLoading] = useState(false);

  const load = useCallback(() => {
    const ac = new AbortController();
    setLoading(true);
    setError(undefined);
    api
      .listTickets({ status: TABS[tab].status, size: 50 }, { signal: ac.signal })
      .then((p) => !ac.signal.aborted && setItems(p.items))
      .catch(() => !ac.signal.aborted && setError('Không tải được danh sách. Kéo xuống để thử lại.'))
      .finally(() => !ac.signal.aborted && setLoading(false));
    return () => ac.abort();
  }, [api, tab]);
  // Đọc lại mỗi khi quay về màn này hoặc đổi tab; bỏ kết quả cũ
  useFocusEffect(load);

  return (
    <View style={s.page}>
      <Stack.Screen
        options={{
          headerRight: () => (
            <Pressable onPress={logout} accessibilityRole="button" hitSlop={12}>
              <Text style={s.link}>Đăng xuất</Text>
            </Pressable>
          ),
        }}
      />
      <Text style={s.hello}>Xin chào, {user?.fullName}</Text>
      {/* Mẫu ePass: dãy chip lọc ngang, chip đang chọn tô màu */}
      <ScrollView horizontal showsHorizontalScrollIndicator={false} style={s.chipsBar} contentContainerStyle={s.chips} accessibilityRole="tablist">
        {TABS.map((t, i) => (
          <Pressable key={t.label} onPress={() => (setItems(undefined), setTab(i))} style={[s.chip, i === tab && s.chipOn]} accessibilityRole="tab" accessibilityState={{ selected: i === tab }}>
            <Text style={[s.chipText, i === tab && s.chipTextOn]}>{t.label}</Text>
          </Pressable>
        ))}
      </ScrollView>
      {error && <Text style={s.error}>{error}</Text>}
      <FlatList
        data={items ?? []}
        keyExtractor={(w) => String(w.ticketId)}
        refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} colors={[c.brandText]} />}
        ListEmptyComponent={items && !loading ? <Text style={s.empty}>Không có việc.</Text> : undefined}
        contentContainerStyle={s.list}
        renderItem={({ item: w }) => (
          // Mẫu ePass "Lịch sử giao dịch": mã trong nhãn xám, mốc giờ bên phải, 3 ô thông tin bên dưới
          <Link href={{ pathname: '/jobs/[id]', params: { id: w.ticketId } }} asChild>
            <Pressable style={s.card} android_ripple={{ color: c.brandSoft }} accessibilityRole="button" accessibilityHint="Mở chi tiết việc">
              <View style={s.row}>
                <Text style={s.code}>{w.woCode}</Text>
                <View style={s.due}>
                  <Text style={s.small}>Hạn xử lý</Text>
                  <Text style={isOverdue(w) ? s.dueLate : s.dueText}>
                    {formatDue(w.dueAt)}
                    {isOverdue(w) && ' · quá hạn'}
                  </Text>
                </View>
              </View>
              <Text style={s.title}>{w.title}</Text>
              <View style={s.row}>
                <Text style={s.muted} numberOfLines={1}>{w.targetObject ?? ''}</Text>
                <Text style={s.link}>Xem chi tiết</Text>
              </View>
              <View style={s.divider} />
              <View style={s.boxes}>
                <Box label="Ưu tiên" value={w.priority} />
                <Box label="Nguồn" value={SOURCE_LABEL[w.source]} />
                <Box label="Trạng thái" value={STATUS_LABEL[w.status]} />
              </View>
            </Pressable>
          </Link>
        )}
      />
    </View>
  );
}

function Box({ label, value }: { label: string; value: string }) {
  return (
    <View style={s.box}>
      <Text style={s.boxLabel}>{label}</Text>
      <Text style={s.boxValue}>{value}</Text>
    </View>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, backgroundColor: c.bg },
  hello: { paddingHorizontal: 16, paddingTop: 12, color: c.textSubtle },
  chipsBar: { flexGrow: 0 },
  chips: { gap: 8, paddingHorizontal: 16, paddingVertical: 12 },
  chip: { minHeight: 40, paddingHorizontal: 16, justifyContent: 'center', borderRadius: radius.pill, backgroundColor: c.surface, borderWidth: 1, borderColor: c.border },
  chipOn: { backgroundColor: c.brandText, borderColor: c.brandText },
  chipText: { color: c.textSubtle, fontWeight: '500' },
  chipTextOn: { color: '#fff' },
  list: { gap: 12, paddingHorizontal: 16, paddingBottom: 24 },
  // Link asChild bỏ qua style dạng hàm nên dùng android_ripple thay trạng thái pressed
  card: { backgroundColor: c.surface, borderRadius: radius.card, padding: 16, gap: 8, overflow: 'hidden' },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 12 },
  code: { backgroundColor: c.bg, borderRadius: radius.lg, paddingHorizontal: 10, paddingVertical: 4, fontSize: 16, fontWeight: '600', color: c.text, overflow: 'hidden' },
  due: { alignItems: 'flex-end' },
  small: { fontSize: 12, color: c.textSubtle },
  dueText: { color: c.text },
  dueLate: { color: c.danger, fontWeight: '600' },
  title: { fontSize: 17, fontWeight: '600', color: c.text },
  muted: { flex: 1, color: c.textSubtle },
  divider: { borderTopWidth: 1, borderStyle: 'dashed', borderColor: c.border, marginVertical: 4 },
  boxes: { flexDirection: 'row', gap: 8 },
  box: { flex: 1, borderWidth: 1, borderColor: c.border, borderRadius: radius.xl, paddingVertical: 8, paddingHorizontal: 6, alignItems: 'center', gap: 2 },
  boxLabel: { fontSize: 12, color: c.brandText },
  boxValue: { fontSize: 13, fontWeight: '600', color: c.text, textAlign: 'center' },
  empty: { textAlign: 'center', color: c.textSubtle, marginTop: 32 },
  error: { color: c.danger, paddingHorizontal: 16 },
  link: { color: c.brandText, fontWeight: '500' },
});
