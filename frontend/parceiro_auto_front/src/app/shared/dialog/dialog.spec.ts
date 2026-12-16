import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';

import { Dialog } from './dialog';

@Component({
  imports: [Dialog],
  template: `
    <button id="opener" type="button" (click)="open.set(true)">Abrir</button>
    @if (open()) {
      <app-dialog title="Excluir conta" [busy]="busy()" (closed)="open.set(false)">
        <p>Excluir a conta?</p>
      </app-dialog>
    }
  `,
})
class Host {
  open = signal(false);
  busy = signal(false);
}

describe('Dialog', () => {
  const setup = async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.detectChanges();
    const opener = fixture.nativeElement.querySelector('#opener') as HTMLButtonElement;
    document.body.appendChild(fixture.nativeElement);
    opener.focus();
    opener.click();
    fixture.detectChanges();
    await fixture.whenStable();
    return { fixture, opener, dialog: () => fixture.nativeElement.querySelector('dialog') as HTMLDialogElement | null };
  };

  it('dá nome à janela, trava a página e foca o fechar', async () => {
    const { dialog } = await setup();

    const title = document.getElementById(dialog()!.getAttribute('aria-labelledby')!);
    expect(title?.textContent).toBe('Excluir conta');
    expect(document.documentElement.classList.contains('dialog-open')).toBe(true);
    expect(document.activeElement?.getAttribute('aria-label')).toBe('Fechar');
  });

  it('Esc e clique fora fecham e o foco volta para quem abriu', async () => {
    const { fixture, opener, dialog } = await setup();

    dialog()!.dispatchEvent(new Event('cancel', { cancelable: true }));
    fixture.detectChanges();

    expect(dialog()).toBeNull();
    expect(document.activeElement).toBe(opener);
    expect(document.documentElement.classList.contains('dialog-open')).toBe(false);

    opener.click();
    fixture.detectChanges();
    await fixture.whenStable();
    dialog()!.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    fixture.detectChanges();
    expect(dialog()).toBeNull();
  });

  it('não fecha enquanto salva', async () => {
    const { fixture, dialog } = await setup();
    fixture.componentInstance.busy.set(true);
    fixture.detectChanges();

    dialog()!.dispatchEvent(new Event('cancel', { cancelable: true }));
    fixture.detectChanges();

    expect(dialog()).not.toBeNull();
    fixture.nativeElement.remove();
  });
});
