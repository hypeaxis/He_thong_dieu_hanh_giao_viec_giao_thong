import { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { useLocalSearchParams } from 'expo-router';
import { ApiError, formatDue, formatTime, SOURCE_LABEL, STATUS_LABEL, type WoDetail } from '@wo/shared';
import { useSession } from '../../session';

// M01: đọc T03 (không phân trang). Nút Tiếp nhận/Từ chối/Tạm dừng/Tiếp tục/Hoàn thành thuộc M03–M04.
export default function JobDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { api } = useSession();
  const [wo, setWo] = useState<WoDetail>();
  const [error, setError] = useState<string>();

  const ticketId = Number(id);
  useEffect(() => {
    if (!(ticketId > 0)) return;
    const ac = new AbortController();
    api.getTicket(ticketId, { signal: ac.signal }).then(
      (d) => !ac.signal.aborted && setWo(d),
      (e) => {
        if (ac.signal.aborted) return;
        setError(e instanceof ApiError && e.status === 404 ? 'Việc không còn được giao cho bạn.' : 'Không tải được việc.');
      },
    );
    return () => ac.abort();
  }, [api, ticketId]);

  if (!(ticketId > 0)) return <Text style={[s.page, s.error]}>Mã việc không hợp lệ.</Text>;
  if (error) return <Text style={[s.page, s.error]}>{error}</Text>;
  if (!wo) return <Text style={[s.page, s.muted]}>Đang tải…</Text>;

  const field = (label: string, value: string | number | null) => (
    <View style={s.field}>
      <Text style={s.muted}>{label}</Text>
      <Text>{value ?? '—'}</Text>
    </View>
  );

  return (
    <ScrollView contentContainerStyle={s.page}>
      <Text style={s.h1}>{wo.title}</Text>
      {field('Mã', wo.woCode)}
      {field('Trạng thái', STATUS_LABEL[wo.status])}
      {field('Ưu tiên', wo.priority)}
      {field('Hạn', formatDue(wo.dueAt))}
      {field('Nguồn', SOURCE_LABEL[wo.source])}
      {field('Đối tượng', wo.targetObject)}
      {field('Mô tả', wo.description)}
      {field('Lượt giao', wo.assignmentNo)}
      {!!wo.lastReworkReason && field('Lý do không duyệt', wo.lastReworkReason)}
      <Text style={s.h2}>Bằng chứng đã gửi</Text>
      {wo.evidences.length === 0 && <Text style={s.muted}>Chưa gửi lần nào.</Text>}
      {wo.evidences.map((e) => (
        <View key={e.assignmentNo} style={s.card}>
          <Text style={s.muted}>Lượt {e.assignmentNo} · {formatTime(e.submittedAt)}</Text>
          {!!e.description && <Text>{e.description}</Text>}
          {e.images.length > 0 && <Text>{e.images.length} ảnh</Text>}
          {!!e.reworkReason && <Text style={s.error}>Không duyệt: {e.reworkReason}</Text>}
        </View>
      ))}
    </ScrollView>
  );
}

const s = StyleSheet.create({
  page: { padding: 16, gap: 8 },
  h1: { fontSize: 20, fontWeight: 'bold' },
  h2: { fontSize: 16, fontWeight: 'bold', marginTop: 12 },
  field: { flexDirection: 'row', justifyContent: 'space-between', gap: 12 },
  card: { backgroundColor: '#fff', borderRadius: 8, padding: 12, gap: 4, borderWidth: 1, borderColor: '#eee' },
  muted: { color: '#666' },
  error: { color: '#c62828' },
});
