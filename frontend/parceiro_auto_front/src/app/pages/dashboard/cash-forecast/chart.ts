import { DailyBalance } from './cash-forecast.model';

export interface ChartGeometry {
  points: string;
  zeroY: number;
  marker: { x: number; y: number } | null;
}

// Converte o saldo dia a dia em coordenadas de um SVG width x height.
// A faixa vertical sempre inclui o zero, para a linha do "vermelho" aparecer.
export function chartGeometry(
  days: DailyBalance[],
  firstNegativeDate: string | null,
  width: number,
  height: number,
): ChartGeometry {
  if (days.length === 0) {
    return { points: '', zeroY: height, marker: null };
  }
  const balances = days.map(day => day.balance);
  const max = Math.max(...balances, 0);
  const min = Math.min(...balances, 0);
  const range = max - min || 1;
  const step = days.length > 1 ? width / (days.length - 1) : 0;
  const y = (value: number) => Math.round(((max - value) / range) * height * 10) / 10;
  const x = (index: number) => Math.round(index * step * 10) / 10;

  const points = days.map((day, index) => `${x(index)},${y(day.balance)}`).join(' ');
  const negativeIndex = firstNegativeDate ? days.findIndex(day => day.date === firstNegativeDate) : -1;
  const marker = negativeIndex >= 0 ? { x: x(negativeIndex), y: y(days[negativeIndex].balance) } : null;

  return { points, zeroY: y(0), marker };
}
