import { Injectable, signal } from '@angular/core';

export type ThemeChoice = 'dark' | 'light' | 'system';
export type TextSize = 'md' | 'lg';

const THEME_KEY = 'theme';
const SIZE_KEY = 'text-size';

/** Preferências de leitura do menu Ajustes, salvas neste navegador. */
@Injectable({ providedIn: 'root' })
export class PrefsService {
  private readonly light = window.matchMedia?.('(prefers-color-scheme: light)');

  readonly theme = signal<ThemeChoice>(read(THEME_KEY, ['dark', 'light', 'system'], 'dark'));
  readonly size = signal<TextSize>(read(SIZE_KEY, ['md', 'lg'], 'md'));

  constructor() {
    this.light?.addEventListener?.('change', () => this.theme() === 'system' && this.apply());
    this.apply();
  }

  setTheme(theme: ThemeChoice): void {
    this.theme.set(theme);
    save(THEME_KEY, theme);
    // Cruzamento curto entre os temas, onde o navegador permite e a pessoa não pediu menos movimento.
    const reduce = window.matchMedia?.('(prefers-reduced-motion: reduce)').matches;
    if (document.startViewTransition && !reduce) document.startViewTransition(() => this.apply());
    else this.apply();
  }

  setSize(size: TextSize): void {
    this.size.set(size);
    save(SIZE_KEY, size);
    this.apply();
  }

  private apply(): void {
    const choice = this.theme();
    const theme = choice === 'system' ? (this.light?.matches ? 'light' : 'dark') : choice;
    const root = document.documentElement;
    root.dataset['theme'] = theme;
    root.dataset['bsTheme'] = theme;
    root.dataset['size'] = this.size();
  }
}

function read<T extends string>(key: string, allowed: readonly T[], fallback: T): T {
  try {
    const value = localStorage.getItem(key) as T | null;
    return value && allowed.includes(value) ? value : fallback;
  } catch {
    return fallback;
  }
}

function save(key: string, value: string): void {
  try {
    localStorage.setItem(key, value);
  } catch {
    /* navegador sem armazenamento: vale só nesta aba */
  }
}
