import { useCallback, useEffect, useRef, useState } from 'react';
import { ActivityIndicator, Alert, Image, Pressable, ScrollView, StyleSheet, Text, TextInput, View } from 'react-native';
import { router, useFocusEffect, useLocalSearchParams } from 'expo-router';
import { ApiError, type WoDetail } from '@wo/shared';
import { draftKey, drafts, judgeAfterError, MAX_DESCRIPTION, MAX_IMAGES, photoProblem, resetUploads, settleDraft, settleUploads, UploadCountError, uploadPending, type Photo } from '../../../evidence';
import { pickPhotos, putPhoto } from '../../../photos';
import { jobsChanged } from '../../../push/inbox';
import { useSession } from '../../../session';
import { c, radius } from '../../../theme';

const STATUS_TEXT: Record<Photo['status'], string> = { ready: 'Chờ tải', uploading: 'Đang tải…', done: 'Đã tải', error: 'Lỗi' };

// M04: mô tả hoặc ảnh. Ảnh: T09 xin link → PUT từng ảnh → T10 với khóa đã PUT xong.
export default function CompleteScreen() {
  const { id } = useLocalSearchParams<{ id: string }>();
  const { api, user } = useSession();
  const ticketId = Number(id);
  // Bản T03 lúc mở form: version của bản này là version gửi đi, chỉ đổi khi người dùng xác nhận bản mới
  const [wo, setWo] = useState<WoDetail>();
  const [error, setError] = useState<string>();
  const [text, setText] = useState('');
  const [photos, setPhotos] = useState<Photo[]>([]);
  const [busy, setBusy] = useState(false);
  const [picking, setPicking] = useState(false);
  const [msg, setMsg] = useState<string>();
  const [photoMsg, setPhotoMsg] = useState<string>();
  // Đã bấm Gửi kèm ảnh mà chưa nộp được, vì bất kỳ lỗi gì: nếu FT bỏ hết ảnh thì hỏi lại trước khi nộp chỉ chữ (M04)
  const [triedPhotos, setTriedPhotos] = useState(false);

  const key = wo && user ? draftKey(user.id, wo.ticketId, wo.assignmentNo) : undefined;

  // Rời màn (Back, chạm thông báo, đăng xuất) thì lần nộp đang chạy hết hiệu lực: giữ nháp, không gửi ngầm (E13)
  const attempt = useRef(0);
  useFocusEffect(
    useCallback(
      () => () => {
        attempt.current++;
        setPhotos(settleUploads);
      },
      [],
    ),
  );

  useEffect(() => {
    if (!(ticketId > 0) || !user) return;
    const ac = new AbortController();
    api.getTicket(ticketId, { signal: ac.signal }).then(
      (d) => {
        if (ac.signal.aborted) return;
        if (d.status !== 'IN_PROGRESS') return setError('Việc không còn ở bước đang thực hiện, không nộp được.');
        setWo(d);
        const draft = drafts.get(draftKey(user.id, d.ticketId, d.assignmentNo));
        setText(draft?.text ?? '');
        setPhotos(settleUploads(draft?.photos ?? []));
      },
      (e) => !ac.signal.aborted && setError(e instanceof ApiError && e.status === 404 ? 'Việc không còn được giao cho bạn.' : 'Không tải được việc. Quay lại rồi thử lại.'),
    );
    return () => ac.abort();
  }, [api, ticketId, user]);

  // Mọi thay đổi chữ/ảnh ghi vào nháp, rời màn rồi quay lại vẫn còn
  function keep(next: { text?: string; photos?: Photo[] }) {
    // Lấy phần còn lại từ nháp, không từ state: chữ gõ trong lúc chờ xử lý ảnh chưa có trong state của lần gọi này
    const old = key ? drafts.get(key) : undefined;
    const t = next.text ?? old?.text ?? text;
    const p = next.photos ?? old?.photos ?? photos;
    if (next.text !== undefined) setText(t);
    if (next.photos !== undefined) setPhotos(p);
    if (key) drafts.set(key, { text: t, photos: p });
  }

  async function add(source: 'camera' | 'library') {
    if (busy || picking) return;
    setPicking(true);
    setPhotoMsg(undefined);
    try {
      const got = await pickPhotos(source, MAX_IMAGES - photos.length);
      if (got) keep({ photos: [...photos, ...got].slice(0, MAX_IMAGES) });
    } catch (e) {
      setPhotoMsg(
        (e as Error).message === 'camera-denied'
          ? 'Chưa cho phép dùng camera. Bạn vẫn có thể chọn ảnh từ thư viện hoặc chỉ nhập mô tả.'
          : 'Không xử lý được ảnh này, chọn ảnh khác.',
      );
    } finally {
      setPicking(false);
    }
  }

  async function submit(textOnlyOk = false) {
    if (!wo || busy) return; // chặn nhấn đôi
    const description = text.trim();
    if (!description && photos.length === 0) return setMsg('Cần mô tả hoặc ít nhất 1 ảnh.');
    if (description.length > MAX_DESCRIPTION) return setMsg(`Mô tả tối đa ${MAX_DESCRIPTION.toLocaleString('vi-VN')} ký tự.`);
    if (triedPhotos && photos.length === 0 && !textOnlyOk) {
      return Alert.alert('Nộp chỉ mô tả?', 'Bạn đã bỏ hết ảnh. Lượt này sẽ chỉ có mô tả, không có ảnh.', [
        { text: 'Để tôi thêm ảnh', style: 'cancel' },
        { text: 'Nộp chỉ mô tả', onPress: () => void submit(true) },
      ]);
    }
    if (photos.length > 0) setTriedPhotos(true);
    // Kiểm tra từng ảnh trước khi xin link; báo cạnh ảnh
    const bad = photos.map((p) => ({ ...p, error: photoProblem(p) ?? undefined }));
    if (bad.some((p) => p.error)) {
      keep({ photos: bad.map((p) => (p.error ? { ...p, status: 'error' as const } : p)) });
      return setPhotoMsg('Có ảnh không đạt điều kiện, bỏ ảnh đó rồi gửi lại.');
    }
    const sent = { assignmentNo: wo.assignmentNo, version: wo.version };
    const my = ++attempt.current;
    const left = () => attempt.current !== my;
    setBusy(true);
    setMsg(undefined);
    setPhotoMsg(undefined);
    try {
      const up = await uploadPending({
        photos,
        issue: (files) => api.issueUploadUrls(wo.ticketId, { expectedVersion: sent.version, files }),
        put: putPhoto,
        onChange: (p) => !left() && keep({ photos: p }),
        stopped: left,
      });
      if (left()) return;
      keep({ photos: up.photos });
      if (!up.ok) return setPhotoMsg('Có ảnh chưa tải lên được. Bấm Gửi để thử lại, hoặc bỏ ảnh lỗi.');
      const imageKeys = up.photos.map((p) => p.objectKey!);
      await api.complete(wo.ticketId, { expectedVersion: sent.version, ...(description ? { description } : {}), imageKeys });
      if (left()) {
        // T10 đã gửi trước khi rời màn, không rút lại được: bỏ nháp, báo màn đang mở đọc lại; không tự lùi màn
        if (key) drafts.delete(key);
        return jobsChanged();
      }
      finish();
    } catch (e) {
      if (left()) return jobsChanged(); // màn đang mở tự đọc lại trạng thái thật
      if (e instanceof ApiError && e.status === 422) {
        const fe = e.body.fieldErrors[0];
        if (e.body.code === 'INVALID_IMAGE' || fe?.field === 'imageKeys' || fe?.field === 'files') {
          // Server từ chối ảnh: giữ ảnh, bỏ khóa cũ để lần sau xin link mới; không tự bỏ ảnh để gửi chữ
          keep({ photos: resetUploads(photos) });
          setPhotoMsg(fe?.message ?? e.body.message);
        } else setMsg(fe?.message ?? e.body.message);
        return;
      }
      if (e instanceof UploadCountError) return setMsg(e.message);
      // 409, 404, mất phản hồi hoặc 5xx: đọc T03 đối chiếu lượt, không tự gửi lại
      const now = await api.getTicket(wo.ticketId).catch((err) => (err instanceof ApiError && err.status === 404 ? ('gone' as const) : undefined));
      if (left()) return;
      if (!now) {
        setMsg('Chưa rõ kết quả và không đọc lại được việc. Kiểm tra mạng rồi bấm Gửi lại; nếu đã nộp, máy chủ sẽ từ chối lần gửi trùng.');
        return;
      }
      const outcome = judgeAfterError(sent, now);
      if (outcome === 'submitted') return finish();
      if (outcome === 'retry') return setMsg('Chưa nộp được (mất kết nối hoặc máy chủ lỗi). Bấm Gửi để thử lại.');
      if (outcome === 'changed' && now !== 'gone') {
        // Version đổi sau khi PUT: link cũ gắn version cũ, xin link mới và tải lại khi người dùng xác nhận (04 mục 4)
        setWo(now);
        keep({ photos: resetUploads(photos) });
        setMsg(`Việc vừa thay đổi (ưu tiên ${now.priority}, ${now.alarms.length} cảnh báo). Xem lại rồi bấm Gửi để xác nhận nộp.`);
        return;
      }
      const ended = outcome === 'blocked' ? 'blocked' : 'gone';
      if (key) settleDraft(key, ended);
      setWo(undefined);
      setError(ended === 'blocked' ? 'Việc đang tạm dừng nên chưa nộp được. Mô tả và ảnh vẫn được giữ: quay lại, bấm Tiếp tục rồi mở lại Hoàn thành.' : 'Việc không còn được giao cho bạn hoặc đã sang lượt khác.');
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
  const locked = busy || picking; // khóa thứ tự danh sách khi đang tải
  const full = photos.length >= MAX_IMAGES;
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
          onChangeText={(v) => keep({ text: v })}
          multiline
          maxLength={MAX_DESCRIPTION}
          editable={!busy}
          placeholder="Ví dụ: đã thay cầu chì, đo lại điện áp 220V"
          accessibilityLabel="Mô tả công việc đã làm"
        />
        <Text style={s.muted}>{len.toLocaleString('vi-VN')}/{MAX_DESCRIPTION.toLocaleString('vi-VN')}</Text>
      </View>
      <View style={s.card}>
        <Text style={s.h2}>
          Ảnh ({photos.length}/{MAX_IMAGES})
        </Text>
        {photos.map((p, i) => (
          <View key={p.id} style={s.photo}>
            <Image source={{ uri: p.uri }} style={s.thumb} accessibilityLabel={`Ảnh ${i + 1}`} />
            <View style={s.photoInfo}>
              <Text style={p.status === 'error' ? s.error : s.body}>
                Ảnh {i + 1} · {STATUS_TEXT[p.status]}
              </Text>
              <Text style={s.muted}>
                {p.sizeBytes < 1_048_576 ? `${Math.ceil(p.sizeBytes / 1024)} KB` : `${(p.sizeBytes / 1_048_576).toFixed(1)} MB`} · {p.width}×{p.height}
              </Text>
              {!!p.error && <Text style={s.error}>{p.error}</Text>}
            </View>
            {p.status === 'uploading' ? (
              <ActivityIndicator color={c.brandText} />
            ) : (
              <Pressable onPress={() => keep({ photos: photos.filter((x) => x.id !== p.id) })} disabled={locked} hitSlop={8} accessibilityRole="button" accessibilityLabel={`Bỏ ảnh ${i + 1}`}>
                <Text style={[s.link, locked && s.dim]}>Bỏ</Text>
              </Pressable>
            )}
          </View>
        ))}
        {photoMsg && <Text style={s.error} accessibilityRole="alert">{photoMsg}</Text>}
        <View style={s.row}>
          <Btn label="Chụp ảnh" onPress={() => add('camera')} disabled={locked || full} />
          <Btn label="Chọn ảnh" onPress={() => add('library')} disabled={locked || full} />
        </View>
        {picking && <Text style={s.muted}>Đang xử lý ảnh…</Text>}
        <Text style={s.muted}>Tối đa {MAX_IMAGES} ảnh. Ảnh lớn được thu nhỏ tự động. Nháp giữ khi rời màn này, xóa khi đăng xuất.</Text>
      </View>
      {msg && <Text style={s.error} accessibilityRole="alert">{msg}</Text>}
      <Pressable
        style={({ pressed }) => [s.button, pressed && s.pressed, locked && s.disabled]}
        onPress={() => void submit()}
        disabled={locked}
        accessibilityRole="button"
        accessibilityState={{ disabled: locked, busy }}
      >
        {busy ? <ActivityIndicator color="#fff" /> : <Text style={s.buttonText}>Gửi hoàn thành</Text>}
      </Pressable>
    </ScrollView>
  );
}

function Btn(p: { label: string; onPress(): void; disabled?: boolean }) {
  return (
    <Pressable style={[s.btn, p.disabled && s.dim]} onPress={p.onPress} disabled={p.disabled} accessibilityRole="button" accessibilityState={{ disabled: !!p.disabled }}>
      <Text style={s.btnText}>{p.label}</Text>
    </Pressable>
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
  photo: { flexDirection: 'row', alignItems: 'center', gap: 12 },
  thumb: { width: 64, height: 64, borderRadius: radius.md, backgroundColor: c.bg },
  photoInfo: { flex: 1, gap: 2 },
  row: { flexDirection: 'row', gap: 12 },
  btn: { flex: 1, minHeight: 48, borderRadius: radius.xl, borderWidth: 1, borderColor: c.brandText, alignItems: 'center', justifyContent: 'center' },
  btnText: { color: c.brandText, fontSize: 16, fontWeight: '600' },
  link: { color: c.brandText, fontWeight: '600' },
  dim: { opacity: 0.5 },
  button: { backgroundColor: c.brandText, borderRadius: radius.xl, minHeight: 48, alignItems: 'center', justifyContent: 'center' },
  pressed: { backgroundColor: c.brandTextStrong },
  disabled: { opacity: 0.5 },
  buttonText: { color: '#fff', fontSize: 18, fontWeight: '500' },
  muted: { color: c.textSubtle },
  error: { color: c.danger },
});
