import { useCallback, useState } from 'react';
import { FlatList, Pressable, RefreshControl, StyleSheet, Text, View } from 'react-native';
import { Link, Stack, useFocusEffect } from 'expo-router';
import { formatDue, isOverdue, SOURCE_LABEL, STATUS_LABEL, type Status, type Wo } from '@wo/shared';
import { useSession } from '../../session';

// Bốn tab theo file 08 mục M02; Đang thực hiện gồm cả Tạm dừng
const TABS: { label: string; status: Status[] }[] = [
  { label: 'Chờ nhận', status: ['WAITING_FT'] },
  { label: 'Đang làm', status: ['IN_PROGRESS', 'PAUSED'] },
  { label: 'Chờ duyệt', status: ['PENDING_APPROVAL'] },
  { label: 'Đã đóng', status: ['CLOSED'] },
];
const PRIORITY_COLOR = { P1: '#c62828', P2: '#ef6c00', P3: '#1565c0', P4: '#607d8b' } as const;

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
            <Pressable onPress={logout} accessibilityRole="button" hitSlop={8}>
              <Text style={s.link}>Đăng xuất</Text>
            </Pressable>
          ),
        }}
      />
      <Text style={s.muted}>{user?.fullName}</Text>
      <View style={s.tabs} accessibilityRole="tablist">
        {TABS.map((t, i) => (
          <Pressable key={t.label} onPress={() => (setItems(undefined), setTab(i))} style={[s.tab, i === tab && s.tabOn]} accessibilityRole="tab" accessibilityState={{ selected: i === tab }}>
            <Text style={i === tab ? s.tabTextOn : undefined}>{t.label}</Text>
          </Pressable>
        ))}
      </View>
      {error && <Text style={s.error}>{error}</Text>}
      <FlatList
        data={items ?? []}
        keyExtractor={(w) => String(w.ticketId)}
        refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} />}
        ListEmptyComponent={items && !loading ? <Text style={s.muted}>Không có việc.</Text> : undefined}
        contentContainerStyle={{ gap: 8, paddingBottom: 24 }}
        renderItem={({ item: w }) => (
          <Link href={{ pathname: '/jobs/[id]', params: { id: w.ticketId } }} asChild>
            <Pressable style={s.card} accessibilityRole="button">
              <View style={s.row}>
                <Text style={s.code}>{w.woCode}</Text>
                <Text style={[s.badge, { backgroundColor: PRIORITY_COLOR[w.priority] }]}>{w.priority}</Text>
              </View>
              <Text style={s.title}>{w.title}</Text>
              <Text>{STATUS_LABEL[w.status]} · {SOURCE_LABEL[w.source]}</Text>
              <Text style={isOverdue(w) ? s.error : s.muted}>
                Hạn: {formatDue(w.dueAt)}
                {isOverdue(w) && ' (quá hạn)'}
              </Text>
            </Pressable>
          </Link>
        )}
      />
    </View>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, padding: 12, gap: 8, backgroundColor: '#f5f5f5' },
  tabs: { flexDirection: 'row', gap: 4 },
  tab: { flex: 1, paddingVertical: 10, alignItems: 'center', borderRadius: 6, backgroundColor: '#e0e0e0' },
  tabOn: { backgroundColor: '#1565c0' },
  tabTextOn: { color: '#fff', fontWeight: 'bold' },
  card: { backgroundColor: '#fff', borderRadius: 8, padding: 12, gap: 4 },
  row: { flexDirection: 'row', justifyContent: 'space-between' },
  code: { fontWeight: 'bold' },
  badge: { color: '#fff', paddingHorizontal: 8, borderRadius: 4, overflow: 'hidden' },
  title: { fontSize: 16 },
  muted: { color: '#666' },
  error: { color: '#c62828' },
  link: { color: '#1565c0' },
});
