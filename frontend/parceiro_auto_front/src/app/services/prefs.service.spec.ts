import { TestBed } from '@angular/core/testing';

import { PrefsService } from './prefs.service';

describe('PrefsService', () => {
  const root = document.documentElement;

  beforeEach(() => {
    localStorage.clear();
    TestBed.resetTestingModule();
  });

  afterEach(() => localStorage.clear());

  it('começa no escuro e no texto normal quando nada foi salvo', () => {
    const prefs = TestBed.inject(PrefsService);

    expect(prefs.theme()).toBe('dark');
    expect(prefs.size()).toBe('md');
    expect(root.dataset['theme']).toBe('dark');
    expect(root.dataset['bsTheme']).toBe('dark');
    expect(root.dataset['size']).toBe('md');
  });

  it('salva e aplica o tema e o tamanho escolhidos', () => {
    const prefs = TestBed.inject(PrefsService);

    prefs.setTheme('light');
    prefs.setSize('lg');

    expect(localStorage.getItem('theme')).toBe('light');
    expect(localStorage.getItem('text-size')).toBe('lg');
    expect(root.dataset['theme']).toBe('light');
    expect(root.dataset['size']).toBe('lg');
  });

  it('lê a escolha salva e ignora valor desconhecido', () => {
    localStorage.setItem('theme', 'light');
    localStorage.setItem('text-size', '<script>');

    const prefs = TestBed.inject(PrefsService);

    expect(prefs.theme()).toBe('light');
    expect(prefs.size()).toBe('md');
  });

  it('"igual ao computador" segue o tema do sistema', () => {
    const original = window.matchMedia;
    window.matchMedia = vi.fn(() => ({ matches: true, addEventListener: vi.fn() })) as unknown as typeof window.matchMedia;
    try {
      const prefs = TestBed.inject(PrefsService);
      prefs.setTheme('system');

      expect(localStorage.getItem('theme')).toBe('system');
      expect(root.dataset['theme']).toBe('light');
    } finally {
      window.matchMedia = original;
    }
  });
});
