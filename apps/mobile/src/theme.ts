// Bộ màu theo mẫu ePass, cùng giá trị với apps/web/app/globals.css.
// "AA": màu đổi so với ePass để chữ đạt tương phản WCAG AA (cam ePass làm chữ chỉ 2.6:1).
export const c = {
  brand: '#ff7b1f',
  brandGradient: 'linear-gradient(135deg, #fe8c00, #ff4f80)',
  brandSoft: '#ffe2cd',
  brandText: '#c2410c', // AA
  brandTextStrong: '#9a3412', // AA
  bg: '#f4f4f4',
  surface: '#fff',
  border: '#e9e9e9',
  borderInput: '#949494', // AA: viền ô nhập 3:1
  text: '#222',
  textSubtle: '#4e4e4e',
  disabledBg: '#ebebeb',
  disabledText: '#bdbdbd',
  danger: '#cc0029', // AA
  dangerSoft: '#fdecef',
} as const;

export const radius = { md: 6, lg: 8, xl: 12, pill: 999, card: 16, sheet: 24 } as const;
