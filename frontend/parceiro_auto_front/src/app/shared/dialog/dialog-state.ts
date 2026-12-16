import { signal } from '@angular/core';

/** Quantas janelas modais estão abertas agora. A página só destrava quando chega a zero. */
export const openDialogs = signal(0);

export function dialogOpened(): void {
  openDialogs.update((count) => count + 1);
  document.documentElement.classList.add('dialog-open');
}

export function dialogClosed(): void {
  openDialogs.update((count) => Math.max(0, count - 1));
  if (openDialogs() === 0) document.documentElement.classList.remove('dialog-open');
}
