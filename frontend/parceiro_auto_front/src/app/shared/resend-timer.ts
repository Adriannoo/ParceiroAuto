import { DestroyRef, computed, signal } from '@angular/core';

/** Intervalo mínimo entre pedidos de código; o servidor aplica a mesma regra. */
export const RESEND_SECONDS = 60;

/** Contagem para "Reenviar código", usada nas telas que mandam código por e-mail. */
export class ResendTimer {
  readonly secondsLeft = signal(0);
  readonly canResend = computed(() => this.secondsLeft() === 0);
  readonly countdown = computed(() => {
    const seconds = this.secondsLeft();
    return `${Math.floor(seconds / 60)}:${String(seconds % 60).padStart(2, '0')}`;
  });

  private timer: ReturnType<typeof setInterval> | null = null;

  constructor(destroyRef: DestroyRef) {
    destroyRef.onDestroy(() => this.stop());
  }

  start(): void {
    this.stop();
    this.secondsLeft.set(RESEND_SECONDS);
    this.timer = setInterval(() => {
      this.secondsLeft.update((seconds) => Math.max(seconds - 1, 0));
      if (this.secondsLeft() === 0) this.stop();
    }, 1000);
  }

  private stop(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
  }
}
