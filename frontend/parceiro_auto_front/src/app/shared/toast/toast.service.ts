import { Injectable, signal } from '@angular/core';

export type ToastTone = 'info' | 'error';

export interface Toast {
  id: number;
  text: string;
  tone: ToastTone;
}

const DURATION_MS: Record<ToastTone, number> = { info: 6000, error: 10000 };

/** Aviso curto no rodapé da tela: confirma uma ação ou explica uma falha, sem bloquear. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly current = signal<Toast | null>(null);
  private timer: ReturnType<typeof setTimeout> | undefined;
  private nextId = 0;

  show(text: string, tone: ToastTone = 'info'): void {
    this.current.set({ id: ++this.nextId, text, tone });
    this.resume();
  }

  /** Enquanto a pessoa lê (mouse em cima ou foco no aviso), ele não some. */
  pause(): void {
    clearTimeout(this.timer);
  }

  resume(): void {
    const toast = this.current();
    clearTimeout(this.timer);
    if (toast) this.timer = setTimeout(() => this.dismiss(), DURATION_MS[toast.tone]);
  }

  dismiss(): void {
    clearTimeout(this.timer);
    this.current.set(null);
  }
}
