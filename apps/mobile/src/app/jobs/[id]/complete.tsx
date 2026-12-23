import { useEffect, useState } from 'react';
import { ActivityIndicator, Alert, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useLocalSearchParams } from 'expo-router';
import { ApiError, type WoDetail } from '@wo/shared';
import { draftKey, drafts, judgeAfterError, MAX_DESCRIPTION } from '../../../evidence';
import { useSession } from '../../../session';
import { c, radius } from '../../../theme';

// M04 bản chỉ mô tả: T10 với imageKeys rỗng. Chụp/chọn ảnh (T09 + PUT) làm sau.
export default function CompleteScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { api, user } = useSession();
  const ticketId = Number(id);
  // Bản T03 lúc mở form: version của bản này là version gửi đi, chỉ đổi khi người dùng xác nhận bản mới
  const [wo, setWo] = useState<WoDetail>();
  const [error, setError] = useState<string>();
  const [text, setText] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<string>();

  const key = wo && user ? draftKey(user.id, wo.ticketId, wo.assignmentNo) : undefined;

  useEffect(() => {
    if (!(ticketId > 0) || !user) return;
    const ac = new AbortController();
    api.getTicket(ticketId, { signal: ac.signal }).then(
      (d) => {
        if (ac.signal.aborted) return;
        if (d.status !== 'IN_PROGRESS') return setError('Việc không còn ở bước đang thực hiện, không nộp được.');
        setWo(d);
        setText(drafts.get(draftKey(user.id, d.ticketId, d.assignmentNo)) ?? '');
      },
      (e) => !ac.signal.aborted && setError(e instanceof ApiError && e.status === 404 ? 'Việc không còn được giao cho bạn.' : 'Không tải được việc. Quay lại rồi thử lại.'),
    );
    return () => ac.abort();
  }, [api, ticketId, user]);

  function edit(v: string) {
    setText(v);
    if (key) drafts.set(key, v);
  }

  async function submit() {
    if (!wo || busy) return; // chặn nhấn đôi
    const description = text.trim();
    if (!description) return setMsg('Cần mô tả hoặc ảnh. Nhập mô tả công việc đã làm.');
    if (description.length > MAX_DESCRIPTION) return setMsg(`Mô tả tối đa ${MAX_DESCRIPTION.toLocaleString('vi-VN')} ký tự.`);
    const sent = { assignmentNo: wo.assignmentNo, version: wo.version };
    setBusy(true);
    setMsg(undefined);
    try {
      await api.complete(wo.ticketId, { expectedVersion: sent.version, description, imageKeys: [] });
      finish();
    } catch (e) {
      if (e instanceof ApiError && e.status === 422) {
        setMsg(e.body.fieldErrors[0]?.message ?? e.body.message);
        return;
      }
      // 409, 404, mất phản hồi hoặc 5xx: đọc T03 đối chiếu lượt, không tự gửi lại
      const now = await api.getTicket(wo.ticketId).catch((err) => (err instanceof ApiError && err.status === 404 ? ('gone' as const) : undefined));
      if (!now) {
        setMsg('Chưa rõ kết quả và không đọc lại được việc. Kiểm tra mạng rồi bấm Gửi lại; nếu đã nộp, máy chủ sẽ từ chối lần gửi trùng.');
        return;
      }
      const outcome = judgeAfterError(sent, now);
      if (outcome === 'submitted') return finish();
      if (outcome === 'retry') return setMsg('Chưa nộp được (mất kết nối hoặc máy chủ lỗi). Bấm Gửi để thử lại.');
      if (outcome === 'changed' && now !== 'gone') {
        setWo(now);
        setMsg(`Việc vừa thay đổi (ưu tiên ${now.priority}, ${now.alarms.length} cảnh báo). Xem lại rồi bấm Gửi để xác nhận nộp.`);
        return;
      }
      if (key) drafts.delete(key);
      setWo(undefined);
      setError(outcome === 'blocked' ? 'Việc không còn ở bước đang thực hiện, không nộp được.' : 'Việc không còn được giao cho bạn hoặc đã sang lượt khác.');
    } finally {
      setBusy(false);
    }
  }

  function finish() {
    if (key) drafts.delete(key);
    // Về màn chi tiết, màn đó tự đọc lại và hiện Chờ phê duyệt; không tự hiển thị Đã đóng
    router.back();
    Alert.alert('Đã nộp', `${wo!.woCode} đang chờ CD duyệt.`);
  }

  if (!(ticketId > 0)) return <Text style={[s.page, s.error]}>Mã việc không hợp lệ.</Text>;
  if (error) return <Text style={[s.page, s.error]} accessibilityRole="alert">{error}</Text>;
  if (!wo) return <Text style={[s.page, s.muted]}>Đang tải…</Text>;

  const len = text.trim().length;
  return (
    <ScrollView style={s.page} contentContainerStyle={s.content} keyboardShouldPersistTaps="handled">
      <View style={s.card}>
        <Text style={s.code}>{wo.woCode} · lượt {wo.assignmentNo}</Text>
        <Text style={s.h1} accessibilityRole="header">{wo.title}</Text>
      </View>
      {!!wo.lastReworkReason && (
        <View style={s.rework}>
          <Text style={s.reworkTitle}>CD yêu cầu làm lại</Text>
          <Text style={s.body}>{wo.lastReworkReason}</Text>
        </View>
      )}
      <View style={s.card}>
        <Text style={s.h2}>Mô tả công việc đã làm</Text>
        <TextInput
          style={s.input}
          value={text}
          onChangeText={edit}
          multiline
          maxLength={MAX_DESCRIPTION}
          editable={!busy}
          placeholder="Ví dụ: đã thay cầu chì, đo lại điện áp 220V"
          accessibilityLabel="Mô tả công việc đã làm"
        />
        <Text style={s.muted}>{len.toLocaleString('vi-VN')}/{MAX_DESCRIPTION.toLocaleString('vi-VN')}</Text>
        <Text style={s.muted}>Gửi ảnh sẽ có ở bản sau. Nháp được giữ khi rời màn này, xóa khi đăng xuất.</Text>
        {msg && <Text style={s.error} accessibilityRole="alert">{msg}</Text>}
        <Pressable
          style={({ pressed }) => [s.button, pressed && s.pressed, busy && s.disabled]}
          onPress={submit}
          disabled={busy}
          accessibilityRole="button"
          accessibilityState={{ disabled: busy, busy }}
        >
          {busy ? <ActivityIndicator color="#fff" /> : <Text style={s.buttonText}>Gửi hoàn thành</Text>}
        </Pressable>
      </View>
    </ScrollView>
  );
}

const s = StyleSheet.create({
  page: { flex: 1, backgroundColor: c.bg, padding: 16 },
  content: { gap: 12, paddingBottom: 32 },
  card: { backgroundColor: c.surface, borderRadius: radius.card, padding: 16, gap: 10 },
  code: { color: c.textSubtle, fontWeight: '600' },
  h1: { fontSize: 20, fontWeight: '600', color: c.text },
  h2: { fontSize: 17, fontWeight: '600', color: c.text },
  body: { color: c.text },
  rework: { backgroundColor: c.dangerSoft, borderRadius: radius.card, padding: 16, gap: 4 },
  reworkTitle: { color: c.danger, fontWeight: '600' },
  input: { borderWidth: 1, borderColor: c.borderInput, borderRadius: radius.md, padding: 12, minHeight: 140, fontSize: 16, color: c.text, textAlignVertical: 'top' },
  button: { backgroundColor: c.brandText, borderRadius: radius.xl, minHeight: 48, alignItems: 'center', justifyContent: 'center' },
  pressed: { backgroundColor: c.brandTextStrong },
  disabled: { opacity: 0.5 },
  buttonText: { color: '#fff', fontSize: 18, fontWeight: '500' },
  muted: { color: c.textSubtle },
  error: { color: c.danger },
});
