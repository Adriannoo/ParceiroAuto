import { chartGeometry } from './chart';

describe('chartGeometry', () => {
  const days = [
    { date: '2026-12-15', balance: 100 },
    { date: '2026-12-16', balance: 0 },
    { date: '2026-12-17', balance: -100 },
  ];

  it('posiciona a linha do zero e o primeiro dia negativo', () => {
    const geometry = chartGeometry(days, '2026-12-17', 200, 100);

    expect(geometry.points).toBe('0,0 100,50 200,100');
    expect(geometry.zeroY).toBe(50);
    expect(geometry.marker).toEqual({ x: 200, y: 100 });
  });

  it('sem dia negativo nao desenha marcador e mantem o zero no grafico', () => {
    const geometry = chartGeometry([{ date: '2026-12-15', balance: 50 }], null, 200, 100);

    expect(geometry.points).toBe('0,0');
    expect(geometry.zeroY).toBe(100);
    expect(geometry.marker).toBeNull();
  });

  it('lista vazia gera grafico vazio', () => {
    expect(chartGeometry([], null, 200, 100)).toEqual({ points: '', zeroY: 100, marker: null });
  });
});
