import { Injectable, signal } from '@angular/core';

export type ToastTone = 'info' | 'error';

export interface Toast {
  id: number;
  text: string;
  tone: ToastTone;
}

/** Aviso curto no rodapé da tela: confirma uma ação ou explica uma falha, sem bloquear. */
@Injectable({ providedIn: 'root' })
export class ToastService {
  readonly current = signal<Toast | null>(null);
  private timer: ReturnType<typeof setTimeout> | undefined;
  private nextId = 0;

  show(text: string, tone: ToastTone = 'info', durationMs = 6000): void {
    clearTimeout(this.timer);
    this.current.set({ id: ++this.nextId, text, tone });
    this.timer = setTimeout(() => this.dismiss(), durationMs);
  }

  dismiss(): void {
    clearTimeout(this.timer);
    this.current.set(null);
  }
}
