import { ApiError } from '@wo/shared';

/** Mất phản hồi hoặc máy chủ lỗi: chưa biết server đã ghi hay chưa, không được coi là thất bại */
export const isUnknownResult = (err: unknown): boolean => !(err instanceof ApiError) || err.status >= 500;

/** Lỗi server trả về, đặt cạnh ô tương ứng; ô không có trên form thì gộp vào 'form' */
export function serverErrors<F extends string>(err: unknown, fields: readonly F[]): Partial<Record<F | 'form', string>> {
  const out: Partial<Record<F | 'form', string>> = {};
  if (!(err instanceof ApiError)) return { form: 'Không kết nối được máy chủ.' } as typeof out;
  for (const fe of err.body.fieldErrors) out[fields.find((f) => f === fe.field) ?? 'form'] = fe.message;
  if (err.body.fieldErrors.length === 0) out.form = err.body.message;
  return out;
}
