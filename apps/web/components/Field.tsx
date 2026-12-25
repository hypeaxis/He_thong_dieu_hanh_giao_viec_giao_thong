import { useId, type ReactNode } from 'react';

interface Aria {
  'aria-invalid': boolean;
  'aria-describedby': string | undefined;
}

/** Nhãn, ô nhập, gợi ý và lỗi cạnh ô. children nhận thuộc tính aria để gắn vào ô nhập */
export function Field({ label, error, hint, children }: { label: string; error?: string; hint?: ReactNode; children: (aria: Aria) => ReactNode }) {
  const id = useId();
  return (
    <label>
      {label}
      {children({ 'aria-invalid': !!error, 'aria-describedby': error ? id : undefined })}
      {hint && <span className="muted">{hint}</span>}
      {error && (
        <span className="error" id={id}>
          {error}
        </span>
      )}
    </label>
  );
}
