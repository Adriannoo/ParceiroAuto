// Formatos usados nos cards: reais no padrao brasileiro e data curta dd/mm.
export function brl(value: number): string {
  return value.toLocaleString('pt-BR', { style: 'currency', currency: 'BRL' });
}

export function dayMonth(iso: string): string {
  const [, month, day] = iso.split('-');
  return `${day}/${month}`;
}

// "2026-11" -> "novembro/2026"
export function monthName(competence: string): string {
  const [year, month] = competence.split('-').map(Number);
  const name = new Date(year, month - 1, 1).toLocaleString('pt-BR', { month: 'long' });
  return `${name}/${year}`;
}

// Data de hoje no fuso do navegador, no formato do backend (yyyy-mm-dd).
export function todayIso(now = new Date()): string {
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${now.getFullYear()}-${pad(now.getMonth() + 1)}-${pad(now.getDate())}`;
}
