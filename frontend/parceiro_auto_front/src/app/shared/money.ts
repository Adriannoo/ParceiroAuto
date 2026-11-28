// Soma valores em reais sem erro de ponto flutuante (0.1 + 0.2 = 0.30000000000000004).
// Converte cada valor para centavos inteiros, soma e volta para reais.
export function sumMoney(values: number[]): number {
  const cents = values.reduce((sum, value) => sum + Math.round(value * 100), 0);
  return cents / 100;
}
