import { brl, dayMonth, monthName, todayIso } from './format';

describe('format', () => {
  it('formata reais, dia/mes, mes por extenso e a data de hoje', () => {
    expect(brl(1234.5)).toContain('1.234,50');
    expect(dayMonth('2026-12-05')).toBe('05/12');
    expect(monthName('2026-11')).toBe('novembro/2026');
    expect(todayIso(new Date(2026, 0, 7))).toBe('2026-01-07');
  });
});
