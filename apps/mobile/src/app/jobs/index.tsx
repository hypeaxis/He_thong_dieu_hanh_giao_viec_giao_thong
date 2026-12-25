import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, AppState, FlatList, Pressable, RefreshControl, ScrollView, StyleSheet, Text, View } from 'react-native';
import { Link, router, Stack, useFocusEffect } from 'expo-router';
import { formatDue, isOverdue, SOURCE_LABEL, STATUS_LABEL, type Status, type Wo } from '@wo/shared';
import { DeviceWarning } from '../../DeviceWarning';
import { appendUnique, countJobs, TAB_COUNT, TILES, VIEWS } from '../../jobs';
import { onJobsChanged } from '../../push/inbox';
import { useSession } from '../../session';
import { c, priorityColor, radius } from '../../theme';

const SIZE = 20;
// Việc CD trả lại còn đang ở tay FT thì gắn nhãn để FT đọc lý do trước khi làm
const REWORK_OPEN: readonly Status[] = ['WAITING_FT', 'IN_PROGRESS', 'PAUSED'];

// M02: T02 theo tab hoặc ô số đếm đang chọn, sắp theo server. Kéo làm mới từ trang đầu, cuộn xuống tải thêm theo total.
export default function MyJobsScreen() {
  const { api, user } = useSession();
  const [view, setView] = useState(0); // chỉ số trong VIEWS
  const [counts, setCounts] = useState<number[]>();
  const [items, setItems] = useState<Wo[]>();
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [error, setError] = useState<string>();
  const [loading, setLoading] = useState(false);
  const [more, setMore] = useState(false);
  // Một request tại một thời điểm: kéo làm mới, đổi tab hay quay lại app đều hủy request cũ, không ghi nhầm tab
  const inflight = useRef<AbortController | null>(null);
  const counting = useRef<AbortController | null>(null);

  const fetchPage = useCallback(
    (p: number) => {
      inflight.current?.abort();
      const ac = (inflight.current = new AbortController());
      setLoading(p === 0);
      setMore(p > 0);
      setError(undefined);
      api
        .listTickets({ ...VIEWS[view].filter, page: p, size: SIZE }, { signal: ac.signal })
        .then((res) => {
          if (ac.signal.aborted) return;
          setItems((prev) => (p === 0 ? res.items : appendUnique(prev ?? [], res.items)));
          setTotal(res.total);
          setPage(p);
        })
        .catch(() => !ac.signal.aborted && setError('Không tải được danh sách. Kéo xuống để thử lại.'))
        .finally(() => {
          if (ac.signal.aborted) return;
          setLoading(false);
          setMore(false);
        });
      return () => ac.abort();
    },
    [api, view],
  );
  // Số ở ô đọc lại cùng lúc với danh sách; lỗi thì hiện "–", không giữ số cũ
  const load = useCallback(() => {
    const stop = fetchPage(0);
    counting.current?.abort();
    const ac = (counting.current = new AbortController());
    countJobs((q) => api.listTickets(q, { signal: ac.signal })).then(
      (n) => !ac.signal.aborted && setCounts(n),
      () => !ac.signal.aborted && setCounts(undefined),
    );
    return () => {
      stop();
      ac.abort();
    };
  }, [api, fetchPage]);
  // Đọc lại khi quay về màn này, đổi tab hoặc đưa app từ nền lên (M02 bước 4)
  useFocusEffect(
    useCallback(() => {
      const stop = load();
      const sub = AppState.addEventListener('change', (st) => st === 'active' && load());
      const offPush = onJobsChanged(load); // có thông báo khi app đang mở (M05)
      return () => {
        stop();
        sub.remove();
        offPush();
      };
    }, [load]),
  );
  const loadMore = () => {
    if (!loading && !more && !error && items && items.length < total) fetchPage(page + 1);
  };

  const show = (v: number) => {
    if (v === view) return;
    setItems(undefined);
    setView(v);
  };

  return (
    <View style={s.page}>
      <Stack.Screen
        options={{
          headerRight: () => (
            <Pressable onPress={() => router.push('/settings')} accessibilityRole="button" hitSlop={12}>
              <Text style={s.link}>Cài đặt</Text>
            </Pressable>
          ),
        }}
      />
      <Text style={s.hello}>Xin chào, {user?.fullName}</Text>
      <DeviceWarning />
      <View style={s.tiles}>
        {TILES.map((v, i) => {
          const n = counts?.[i];
          return (
            <Pressable key={v} onPress={() => show(v)} style={[s.tile, v === view && s.tileOn]} android_ripple={{ color: c.brandSoft }} accessibilityRole="button" accessibilityState={{ selected: v === view }} accessibilityLabel={`${VIEWS[v].label}: ${n ?? 'chưa có số'}`}>
              <Text style={[s.tileNumber, !!VIEWS[v].filter.overdue && !!n && s.tileLate]}>{n ?? '–'}</Text>
              <Text style={s.tileLabel}>{VIEWS[v].label}</Text>
            </Pressable>
          );
        })}
      </View>
      {/* Mẫu ePass: dãy chip lọc ngang, chip đang chọn tô màu */}
      <ScrollView horizontal showsHorizontalScrollIndicator={false} style={s.chipsBar} contentContainerStyle={s.chips} accessibilityRole="tablist">
        {VIEWS.slice(0, TAB_COUNT).map((t, i) => (
          <Pressable key={t.label} onPress={() => show(i)} style={[s.chip, i === view && s.chipOn]} accessibilityRole="tab" accessibilityState={{ selected: i === view }}>
            <Text style={[s.chipText, i === view && s.chipTextOn]}>{t.label}</Text>
          </Pressable>
        ))}
      </ScrollView>
      {error && <Text style={s.error}>{error}</Text>}
      <FlatList
        data={items ?? []}
        keyExtractor={(w) => String(w.ticketId)}
        refreshControl={<RefreshControl refreshing={loading} onRefresh={() => void load()} colors={[c.brandText]} />}
        onEndReached={loadMore}
        onEndReachedThreshold={0.5}
        ListHeaderComponent={items && items.length > 0 ? <Text style={s.count}>{items.length}/{total} việc</Text> : undefined}
        ListFooterComponent={more ? <ActivityIndicator color={c.brandText} /> : undefined}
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
              {!!w.lastReworkReason && REWORK_OPEN.includes(w.status) && <Text style={s.rework} numberOfLines={2}>Bị trả lại: {w.lastReworkReason}</Text>}
              <Text style={s.title}>{w.title}</Text>
              <View style={s.row}>
                <Text style={s.muted} numberOfLines={1}>{w.targetObject ?? ''}</Text>
                <Text style={s.link}>Xem chi tiết</Text>
              </View>
              <View style={s.divider} />
              <View style={s.boxes}>
                <Box label="Ưu tiên" value={w.priority} color={priorityColor[w.priority]} />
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

function Box({ label, value, color }: { label: string; value: string; color?: readonly [string, string] }) {
  return (
    <View style={[s.box, color && { backgroundColor: color[0], borderColor: color[0] }]}>
      <Text style={[s.boxLabel, color && { color: color[1] }]}>{label}</Text>
      <Text style={[s.boxValue, color && { color: color[1] }]}>{value}</Text>
    </View>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, backgroundColor: c.bg },
  hello: { paddingHorizontal: 16, paddingTop: 12, color: c.textSubtle },
  tiles: { flexDirection: 'row', gap: 8, paddingHorizontal: 16, paddingTop: 12 },
  tile: { flex: 1, backgroundColor: c.surface, borderRadius: radius.xl, borderWidth: 1, borderColor: c.surface, paddingVertical: 10, paddingHorizontal: 6, alignItems: 'center', gap: 2, overflow: 'hidden' },
  tileOn: { borderColor: c.brandText },
  tileNumber: { fontSize: 22, fontWeight: '600', color: c.text },
  tileLate: { color: c.danger },
  tileLabel: { fontSize: 13, color: c.textSubtle, textAlign: 'center' },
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
  count: { color: c.textSubtle },
  rework: { alignSelf: 'flex-start', backgroundColor: c.dangerSoft, color: c.danger, fontWeight: '600', borderRadius: radius.pill, paddingHorizontal: 10, paddingVertical: 2, overflow: 'hidden' },
  error: { color: c.danger, paddingHorizontal: 16 },
  link: { color: c.brandText, fontWeight: '500' },
});
