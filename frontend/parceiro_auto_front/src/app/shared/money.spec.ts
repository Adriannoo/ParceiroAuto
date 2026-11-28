import { sumMoney } from './money';

describe('sumMoney', () => {
  it('soma centavos sem erro de ponto flutuante', () => {
    expect(sumMoney([0.1, 0.2])).toBe(0.3);
    expect(sumMoney([10.1, 20.2, 30.3])).toBe(60.6);
  });

  it('devolve zero para lista vazia', () => {
    expect(sumMoney([])).toBe(0);
  });
});
