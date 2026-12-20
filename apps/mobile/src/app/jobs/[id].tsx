import { useEffect, useState } from 'react';
import { ScrollView, StyleSheet, Text, View } from 'react-native';
import { useLocalSearchParams } from 'expo-router';
import { ApiError, formatDue, formatTime, isOverdue, SOURCE_LABEL, STATUS_LABEL, type WoDetail } from '@wo/shared';
import { useSession } from '../../session';
import { c, radius } from '../../theme';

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
      <Text style={s.label}>{label}</Text>
      <Text style={s.value}>{value ?? '—'}</Text>
    </View>
  );

  // Mẫu ePass: từng nhóm là một khối trắng trên nền xám
  return (
    <ScrollView style={s.page} contentContainerStyle={s.content}>
      <View style={s.card}>
        <View style={s.row}>
          <Text style={s.code}>{wo.woCode}</Text>
          <Text style={s.status}>{STATUS_LABEL[wo.status]}</Text>
        </View>
        <Text style={s.h1} accessibilityRole="header">{wo.title}</Text>
        <Text style={isOverdue(wo) ? s.dueLate : s.muted}>
          Hạn xử lý: {formatDue(wo.dueAt)}
          {isOverdue(wo) && ' · quá hạn'}
        </Text>
      </View>
      {!!wo.lastReworkReason && (
        <View style={s.rework}>
          <Text style={s.reworkTitle}>CD không duyệt lần trước</Text>
          <Text style={s.body}>{wo.lastReworkReason}</Text>
        </View>
      )}
      <View style={s.card}>
        <Text style={s.h2}>Thông tin</Text>
        {field('Ưu tiên', wo.priority)}
        {field('Nguồn', SOURCE_LABEL[wo.source])}
        {field('Đối tượng', wo.targetObject)}
        {field('Lượt giao', wo.assignmentNo)}
        {field('Mô tả', wo.description)}
      </View>
      <View style={s.card}>
        <Text style={s.h2}>Bằng chứng đã gửi</Text>
        {wo.evidences.length === 0 && <Text style={s.muted}>Chưa gửi lần nào.</Text>}
        {wo.evidences.map((e) => (
          <View key={e.assignmentNo} style={s.evidence}>
            <Text style={s.label}>Lượt {e.assignmentNo} · {formatTime(e.submittedAt)}</Text>
            {!!e.description && <Text style={s.body}>{e.description}</Text>}
            {e.images.length > 0 && <Text style={s.body}>{e.images.length} ảnh</Text>}
            {!!e.reworkReason && <Text style={s.error}>Không duyệt: {e.reworkReason}</Text>}
          </View>
        ))}
      </View>
    </ScrollView>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, backgroundColor: c.bg, padding: 16 },
  content: { gap: 12, paddingBottom: 32 },
  card: { backgroundColor: c.surface, borderRadius: radius.card, padding: 16, gap: 10 },
  row: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', gap: 12 },
  code: { backgroundColor: c.bg, borderRadius: radius.lg, paddingHorizontal: 10, paddingVertical: 4, fontSize: 16, fontWeight: '600', color: c.text, overflow: 'hidden' },
  status: { backgroundColor: c.brandSoft, color: c.brandTextStrong, borderRadius: radius.pill, paddingHorizontal: 12, paddingVertical: 4, fontWeight: '600', overflow: 'hidden' },
  h1: { fontSize: 20, fontWeight: '600', color: c.text },
  h2: { fontSize: 17, fontWeight: '600', color: c.text },
  field: { flexDirection: 'row', justifyContent: 'space-between', gap: 16, paddingVertical: 4 },
  label: { color: c.textSubtle },
  value: { color: c.text, flexShrink: 1, textAlign: 'right' },
  body: { color: c.text },
  evidence: { borderWidth: 1, borderColor: c.border, borderRadius: radius.xl, padding: 12, gap: 4 },
  rework: { backgroundColor: c.dangerSoft, borderRadius: radius.card, padding: 16, gap: 4 },
  reworkTitle: { color: c.danger, fontWeight: '600' },
  dueLate: { color: c.danger, fontWeight: '600' },
  muted: { color: c.textSubtle },
  error: { color: c.danger },
});
