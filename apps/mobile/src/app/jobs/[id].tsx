import { useCallback, useRef, useState } from 'react';
import { ActivityIndicator, Alert, AppState, Image, Modal, Pressable, RefreshControl, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect, useLocalSearchParams, useNavigation } from 'expo-router';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { allowedActions, ApiError, formatDue, formatTime, isOverdue, SOURCE_LABEL, STATUS_LABEL, type Action, type EvidenceImage, type WoDetail } from '@wo/shared';
import { forgetTicket, imageLinks, reuseLink } from '../../evidence';
import { reasonStep } from '../../jobs';
import { jobsChanged, onJobsChanged } from '../../push/inbox';
import { useSession } from '../../session';
import { c, radius } from '../../theme';

// M03: nút theo trạng thái. Hoàn thành mở màn M04, chưa ghi gì.
type FtAction = 'accept' | 'reject' | 'pause' | 'resume';
const LABEL: Record<FtAction | 'complete', string> = { accept: 'Tiếp nhận', reject: 'Từ chối', pause: 'Tạm dừng', resume: 'Tiếp tục', complete: 'Hoàn thành' };
const DONE: Record<FtAction, string> = { accept: 'Đã tiếp nhận việc.', reject: 'Đã trả việc về CD.', pause: 'Đã tạm dừng. Hạn xử lý giữ nguyên.', resume: 'Đã tiếp tục việc.' };
const NEEDS_REASON: readonly Action[] = ['reject', 'pause'];
const GONE = 'Việc không còn được giao cho bạn.';

export default function JobDetailScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { api, user } = useSession();
  const navigation = useNavigation();
  const [wo, setWo] = useState<WoDetail>();
  const [error, setError] = useState<string>();
  const [refreshing, setRefreshing] = useState(false);
  // Thao tác cần lý do đang mở, kèm version lúc mở; nháp lý do giữ qua lần đọc lại
  const [asking, setAsking] = useState<{ action: FtAction; version: number }>();
  const [reason, setReason] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ text: string; bad?: boolean }>();
  const [viewing, setViewing] = useState<{ img: EvidenceImage; label: string }>();
  const inflight = useRef<AbortController | null>(null);

  const ticketId = Number(id);
  const userId = user?.id;
  const gone = useCallback(() => {
    if (userId) forgetTicket(userId, ticketId);
    setWo(undefined);
    setError(GONE);
  }, [userId, ticketId]);
  const load = useCallback(() => {
    if (!(ticketId > 0)) return;
    inflight.current?.abort();
    const ac = (inflight.current = new AbortController());
    setRefreshing(true);
    api
      .getTicket(ticketId, { signal: ac.signal })
      .then(
        (d) => {
          if (ac.signal.aborted) return;
          // WAITING_CD/REJECTED_BY_CD: không còn của FT này, không hiện dữ liệu cũ (M03)
          if (d.status === 'WAITING_CD' || d.status === 'REJECTED_BY_CD') return gone();
          setWo({ ...d, evidences: d.evidences.map((e) => ({ ...e, images: e.images.map(reuseLink) })) });
          setError(undefined);
        },
        (e) => {
          if (ac.signal.aborted) return;
          if (e instanceof ApiError && e.status === 404) return gone();
          // Lỗi mạng khi đã có dữ liệu: giữ bản đang xem, báo không làm mới được
          setError('Không tải được việc. Kéo xuống để thử lại.');
        },
      )
      .finally(() => !ac.signal.aborted && setRefreshing(false));
    return () => ac.abort();
  }, [api, ticketId, gone]);
  // Đọc lại khi màn này được mở, quay về, hoặc app từ nền lên (CD có thể vừa duyệt)
  useFocusEffect(
    useCallback(() => {
      const stop = load();
      const sub = AppState.addEventListener('change', (st) => st === 'active' && load());
      const offPush = onJobsChanged(load); // CD vừa giao lại hoặc duyệt đóng (M05)
      return () => {
        stop?.();
        sub.remove();
        offPush();
        setViewing(undefined); // chạm thông báo mở việc khác: khung ảnh không được che màn mới
      };
    }, [load]),
  );

  async function run(action: FtAction) {
    if (!wo || busy) return; // chặn nhấn đôi
    const r = reason.trim();
    if (NEEDS_REASON.includes(action) && (r.length < 1 || r.length > 500)) return setMsg({ text: 'Nhập lý do (1–500 ký tự).', bad: true });
    const req = { expectedVersion: wo.version };
    setBusy(true);
    setMsg(undefined);
    try {
      if (action === 'reject') {
        // T05 của FT trả receipt 3 trường, không đọc như WO; việc rời khỏi danh sách của mình
        await api.reject(wo.ticketId, { ...req, reason: r });
        // back() lùi màn trên cùng: đã rời màn này thì không lùi nhầm màn khác, chỉ báo màn đang mở đọc lại
        if (navigation.isFocused()) router.back();
        else jobsChanged();
        Alert.alert('Đã từ chối', `${wo.woCode}: ${DONE.reject}`);
        return;
      }
      if (action === 'accept') await api.accept(wo.ticketId, req);
      else if (action === 'pause') await api.pause(wo.ticketId, { ...req, reason: r });
      else await api.resume(wo.ticketId, req);
      setAsking(undefined);
      setReason('');
      setMsg({ text: DONE[action] });
      load();
    } catch (e) {
      // Không tự gửi lại; đọc lại để người dùng thấy trạng thái thật rồi tự quyết
      if (!(e instanceof ApiError) || e.status >= 500) {
        setMsg({ text: 'Chưa rõ kết quả (mất kết nối hoặc máy chủ lỗi). Đã đọc lại việc, kiểm tra trạng thái trước khi bấm lại.', bad: true });
        load();
      } else if (e.status === 409) {
        setMsg({ text: `${e.body.message} Việc vừa thay đổi, xem bản mới rồi quyết định lại.`, bad: true });
        load();
      } else if (e.status === 404) {
        gone();
      } else {
        setMsg({ text: e.body.fieldErrors[0]?.message ?? e.body.message, bad: true });
      }
    } finally {
      setBusy(false);
    }
  }

  if (!(ticketId > 0)) return <Text style={[s.page, s.error]}>Mã việc không hợp lệ.</Text>;
  if (!wo)
    return (
      // Kéo xuống để thử lại khi lần tải đầu lỗi mạng
      <ScrollView style={s.page} refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void load()} />}>
        <Text style={error ? s.error : s.muted}>{error ?? 'Đang tải…'}</Text>
      </ScrollView>
    );

  const actions = allowedActions(wo.status, 'FT').filter((a): a is FtAction | 'complete' => a in LABEL);
  const step = reasonStep(asking, actions, wo.version);
  const open = step === 'closed' ? undefined : asking?.action;

  const field = (label: string, value: string | number | null) => (
    <View style={s.field}>
      <Text style={s.label}>{label}</Text>
      <Text style={s.value}>{value ?? '—'}</Text>
    </View>
  );

  // Mẫu ePass: từng nhóm là một khối trắng trên nền xám
  return (
    <ScrollView
      style={s.page}
      contentContainerStyle={s.content}
      keyboardShouldPersistTaps="handled"
      refreshControl={<RefreshControl refreshing={refreshing} onRefresh={() => void load()} />}
    >
      {!!error && <Text style={s.error} accessibilityRole="alert">{error}</Text>}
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
      {(actions.length > 0 || msg) && (
        <View style={s.card}>
          {msg && <Text style={msg.bad ? s.error : s.ok} accessibilityRole="alert">{msg.text}</Text>}
          {open ? (
            <>
              <Text style={s.h2}>{LABEL[open]}: nhập lý do</Text>
              <TextInput
                style={s.input}
                value={reason}
                onChangeText={setReason}
                multiline
                maxLength={500}
                autoFocus
                editable={!busy}
                placeholder={open === 'reject' ? 'Ví dụ: ngoài địa bàn' : 'Ví dụ: chờ vật tư'}
                accessibilityLabel="Lý do"
              />
              <Text style={s.muted}>{reason.trim().length}/500</Text>
              {step === 'changed' && (
                <>
                  <Text style={s.error} accessibilityRole="alert">Việc vừa thay đổi, ưu tiên hiện tại {wo.priority}. Xem lại thông tin bên dưới rồi mới gửi.</Text>
                  <View style={s.actions}>
                    <Btn label="Đã xem bản mới" onPress={() => (setAsking({ action: open, version: wo.version }), setMsg(undefined))} disabled={busy} secondary />
                  </View>
                </>
              )}
              <View style={s.actions}>
                <Btn label="Hủy" onPress={() => (setAsking(undefined), setReason(''), setMsg(undefined))} disabled={busy} secondary />
                <Btn label={'Gửi ' + LABEL[open].toLowerCase()} onPress={() => run(open)} disabled={busy || step === 'changed'} busy={busy} danger={open === 'reject'} />
              </View>
            </>
          ) : (
            actions.length > 0 && (
              <View style={s.actions}>
                {actions.map((a) =>
                  a === 'complete' ? (
                    <Btn key={a} label={LABEL[a]} onPress={() => (setMsg(undefined), router.push(`/jobs/${wo.ticketId}/complete`))} disabled={busy} />
                  ) : NEEDS_REASON.includes(a) ? (
                    <Btn key={a} label={LABEL[a]} onPress={() => (setAsking({ action: a, version: wo.version }), setMsg(undefined))} disabled={busy} secondary />
                  ) : (
                    <Btn key={a} label={LABEL[a]} onPress={() => run(a)} disabled={busy} busy={busy} />
                  ),
                )}
              </View>
            )
          )}
        </View>
      )}
      {(wo.status === 'PENDING_APPROVAL' || wo.status === 'CLOSED') && (
        <Text style={s.muted}>{wo.status === 'CLOSED' ? 'Việc đã đóng.' : 'Đang chờ CD duyệt. Kéo xuống để xem quyết định mới.'}</Text>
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
        {/* Lượt mới nhất trước, mỗi lượt kèm lý do không duyệt của chính nó (M03) */}
        {[...wo.evidences].sort((a, b) => b.assignmentNo - a.assignmentNo).map((e) => (
          <View key={e.assignmentNo} style={s.evidence}>
            <Text style={s.label}>Lượt {e.assignmentNo} · {formatTime(e.submittedAt)}</Text>
            {!!e.description && <Text style={s.body}>{e.description}</Text>}
            {e.images.length > 0 && (
              <View style={s.photos}>
                {e.images.map((img, i) => {
                  const label = `Ảnh ${i + 1}, lượt ${e.assignmentNo}`;
                  return <Thumb key={img.objectKey} img={img} label={label} busy={refreshing} onOpen={() => setViewing({ img, label })} onRetry={() => void load()} />;
                })}
              </View>
            )}
            {!!e.reworkReason && <Text style={s.error}>Không duyệt: {e.reworkReason}</Text>}
          </View>
        ))}
      </View>
      {viewing && <Viewer {...viewing} onClose={() => setViewing(undefined)} />}
    </ScrollView>
  );
}

// resizeMethod="resize": giải mã theo cỡ hiển thị, ảnh tới 20 triệu điểm ảnh mà giải mã đủ cỡ thì dễ hết bộ nhớ
// shortcut: ảnh nhỏ vẫn tải cả tệp gốc (tối đa 5 MB/ảnh) vì backend chưa có bản thu nhỏ; có thì đổi link ở đây
function Thumb(p: { img: EvidenceImage; label: string; busy: boolean; onOpen(): void; onRetry(): void }) {
  const [failed, setFailed] = useState<string>();
  const url = p.img.getUrl;
  if (!url || failed === url)
    return (
      <Pressable style={[s.thumb, s.thumbFailed]} onPress={p.onRetry} disabled={p.busy} accessibilityRole="button" accessibilityLabel={`${p.label} chưa tải được, chạm để thử lại`}>
        <Text style={s.thumbText}>{p.busy ? 'Đang tải…' : 'Lỗi ảnh. Thử lại'}</Text>
      </Pressable>
    );
  return (
    <Pressable onPress={p.onOpen} accessibilityRole="button" accessibilityLabel={`Xem lớn ${p.label}`}>
      <Image
        source={{ uri: url }}
        style={s.thumb}
        resizeMethod="resize"
        accessibilityLabel={p.label}
        onError={() => (imageLinks.delete(p.img.objectKey), setFailed(url))} // bỏ link hỏng để lần đọc sau lấy link mới
      />
    </Pressable>
  );
}

function Viewer(p: { img: EvidenceImage; label: string; onClose(): void }) {
  const insets = useSafeAreaInsets();
  const [state, setState] = useState<'loading' | 'ok' | 'failed'>('loading');
  return (
    <Modal visible animationType="fade" statusBarTranslucent navigationBarTranslucent onRequestClose={p.onClose}>
      <View style={[s.viewer, { paddingTop: insets.top, paddingBottom: insets.bottom }]}>
        <View style={s.viewerBar}>
          <Text style={s.viewerText}>{p.label}</Text>
          <Pressable style={s.viewerClose} onPress={p.onClose} accessibilityRole="button" accessibilityLabel="Đóng ảnh">
            <Text style={s.btnText}>Đóng</Text>
          </Pressable>
        </View>
        {state === 'loading' && <ActivityIndicator color="#fff" />}
        {state === 'failed' ? (
          <Text style={s.viewerText} accessibilityRole="alert">Ảnh chưa tải được. Đóng lại rồi kéo xuống để làm mới.</Text>
        ) : (
          <Image
            source={{ uri: p.img.getUrl! }}
            style={s.viewerImage}
            resizeMode="contain"
            resizeMethod="resize"
            accessibilityLabel={`${p.label}, bản lớn`}
            onLoad={() => setState('ok')}
            onError={() => (imageLinks.delete(p.img.objectKey), setState('failed'))}
          />
        )}
      </View>
    </Modal>
  );
}

function Btn(p: { label: string; onPress(): void; disabled?: boolean; busy?: boolean; secondary?: boolean; danger?: boolean }) {
  return (
    <Pressable
      style={({ pressed }) => [s.btn, p.secondary ? s.btnSecondary : p.danger ? s.btnDanger : s.btnPrimary, pressed && s.pressed, p.disabled && s.btnDisabled]}
      onPress={p.onPress}
      disabled={p.disabled}
      accessibilityRole="button"
      accessibilityState={{ disabled: !!p.disabled, busy: !!p.busy }}
    >
      {p.busy ? <ActivityIndicator color="#fff" /> : <Text style={p.secondary ? s.btnTextSecondary : s.btnText}>{p.label}</Text>}
    </Pressable>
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
  photos: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 4 },
  thumb: { width: 80, height: 80, borderRadius: radius.md, backgroundColor: c.bg },
  thumbFailed: { alignItems: 'center', justifyContent: 'center', padding: 4 },
  thumbText: { color: c.danger, fontSize: 12, textAlign: 'center' },
  viewer: { flex: 1, backgroundColor: '#000' },
  viewerBar: { flexDirection: 'row', justifyContent: 'space-between', alignItems: 'center', paddingLeft: 16 },
  viewerText: { color: '#fff', padding: 8 },
  viewerClose: { minHeight: 48, minWidth: 72, alignItems: 'center', justifyContent: 'center' },
  viewerImage: { flex: 1 },
  rework: { backgroundColor: c.dangerSoft, borderRadius: radius.card, padding: 16, gap: 4 },
  reworkTitle: { color: c.danger, fontWeight: '600' },
  dueLate: { color: c.danger, fontWeight: '600' },
  muted: { color: c.textSubtle },
  error: { color: c.danger },
  ok: { color: c.text, fontWeight: '600' },
  actions: { flexDirection: 'row', gap: 12 },
  btn: { flex: 1, minHeight: 48, borderRadius: radius.xl, alignItems: 'center', justifyContent: 'center', paddingHorizontal: 12 },
  btnPrimary: { backgroundColor: c.brandText },
  btnDanger: { backgroundColor: c.danger },
  btnSecondary: { backgroundColor: c.surface, borderWidth: 1, borderColor: c.brandText },
  btnDisabled: { opacity: 0.5 },
  pressed: { opacity: 0.8 },
  btnText: { color: '#fff', fontSize: 16, fontWeight: '600' },
  btnTextSecondary: { color: c.brandText, fontSize: 16, fontWeight: '600' },
  input: { borderWidth: 1, borderColor: c.borderInput, borderRadius: radius.md, padding: 12, minHeight: 96, fontSize: 16, color: c.text, textAlignVertical: 'top' },
});
