import { WritableSignal } from '@angular/core';
import { Observable } from 'rxjs';

/** Roda uma requisição marcando "ocupado" e guardando a mensagem de erro, sem repetir esse vai-e-volta em cada tela. */
export function runBusy<T>(
  state: { busy: WritableSignal<boolean>; error: WritableSignal<string | null> },
  request: Observable<T>,
  done: (value: T) => void,
  failed?: () => void,
): void {
  state.error.set(null);
  state.busy.set(true);
  request.subscribe({
    next: value => {
      state.busy.set(false);
      done(value);
    },
    error: (err: Error) => {
      state.busy.set(false);
      state.error.set(err.message);
      failed?.();
    },
  });
}
