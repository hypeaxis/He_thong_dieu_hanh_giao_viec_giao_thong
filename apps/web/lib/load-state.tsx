import { ApiError } from '@wo/shared';

/** Đang tải / lỗi kèm thử lại, dùng chung các trang (07 mục 1) */
export function LoadState({ loading, error, onRetry }: { loading: boolean; error?: unknown; onRetry: () => void }) {
  if (loading) return <p className="muted">Đang tải…</p>;
  if (!error) return null;
  const msg = error instanceof ApiError ? `${error.body.message}${error.body.traceId ? ` (mã ${error.body.traceId})` : ''}` : 'Không kết nối được máy chủ.';
  return (
    <p role="alert" className="error">
      {msg}{' '}
      <button className="link" onClick={onRetry}>
        Thử lại
      </button>
    </p>
  );
}
