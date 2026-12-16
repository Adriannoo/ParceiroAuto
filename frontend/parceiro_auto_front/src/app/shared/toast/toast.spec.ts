import { TestBed } from '@angular/core/testing';

import { openDialogs } from '../dialog/dialog-state';
import { ToastOutlet } from './toast';
import { ToastService } from './toast.service';

describe('Aviso no rodapé', () => {
  afterEach(() => {
    vi.useRealTimers();
    openDialogs.set(0);
  });

  it('confirmação vai para status; erro vai para alert e dura mais', () => {
    vi.useFakeTimers();
    const fixture = TestBed.createComponent(ToastOutlet);
    const toasts = TestBed.inject(ToastService);
    const element = fixture.nativeElement as HTMLElement;

    toasts.show('Empresa excluída.');
    fixture.detectChanges();
    expect(element.querySelector('[role="status"]')?.textContent).toContain('Empresa excluída.');

    toasts.show('Servidor fora do ar.', 'error');
    fixture.detectChanges();
    expect(element.querySelector('[role="alert"]')?.textContent).toContain('Servidor fora do ar.');
    vi.advanceTimersByTime(7000);
    expect(toasts.current()).not.toBeNull();
    vi.advanceTimersByTime(4000);
    expect(toasts.current()).toBeNull();
  });

  it('não some enquanto a pessoa lê', () => {
    vi.useFakeTimers();
    const toasts = TestBed.inject(ToastService);
    toasts.show('Lançado.');
    toasts.pause();
    vi.advanceTimersByTime(20000);
    expect(toasts.current()).not.toBeNull();
    toasts.resume();
    vi.advanceTimersByTime(6000);
    expect(toasts.current()).toBeNull();
  });

  it('o aviso da raiz se esconde com janela aberta', () => {
    const fixture = TestBed.createComponent(ToastOutlet);
    TestBed.inject(ToastService).show('Lançado.');
    openDialogs.set(1);
    fixture.detectChanges();
    expect((fixture.nativeElement as HTMLElement).textContent).not.toContain('Lançado.');
  });
});
