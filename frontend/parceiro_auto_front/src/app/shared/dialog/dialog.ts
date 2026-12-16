import {
  ChangeDetectionStrategy,
  Component,
  ElementRef,
  OnDestroy,
  afterNextRender,
  input,
  output,
  viewChild,
} from '@angular/core';
import { ToastOutlet } from '../toast/toast';
import { dialogClosed, dialogOpened } from './dialog-state';

let nextId = 0;

/**
 * Janela modal do app, sobre o <dialog> nativo: fecha com Esc e no clique fora,
 * prende o foco dentro dela e devolve o foco a quem a abriu.
 * Uso: dentro de um @if, para abrir ao criar e fechar ao destruir.
 */
@Component({
  selector: 'app-dialog',
  imports: [ToastOutlet],
  templateUrl: './dialog.html',
  styleUrl: './dialog.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Dialog implements OnDestroy {
  /** Título lido por leitor de tela ao abrir. */
  title = input.required<string>();
  /** Enquanto salva ou exclui, a janela não fecha. */
  busy = input(false);
  /** Pedido de fechar (Esc, clique fora ou X); quem usa decide e remove o @if. */
  closed = output<void>();

  protected readonly titleId = `dialog-title-${++nextId}`;
  private dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');
  private trigger = document.activeElement as HTMLElement | null;
  private destroyed = false;
  /** O clique fora só vale se o botão também desceu fora da caixa (arrastar seleção não fecha). */
  private pressedOnBackdrop = false;

  constructor() {
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      dialogOpened();
      dialog.showModal?.();
      const target =
        dialog.querySelector<HTMLElement>('[autofocus]') ??
        dialog.querySelector<HTMLElement>('input, select, textarea') ??
        dialog.querySelector<HTMLElement>('.btn-close');
      target?.focus();
    });
  }

  requestClose(): void {
    if (!this.busy()) this.closed.emit();
  }

  /** Esc: o navegador fecharia sozinho; quem fecha é o @if de quem usa. */
  protected onCancel(event: Event): void {
    event.preventDefault();
    this.requestClose();
  }

  /**
   * O navegador pode fechar a janela sem esperar (Esc repetido no Chrome).
   * Enquanto salva, ela volta; fora disso, conta como pedido de fechar.
   */
  protected onClose(): void {
    if (this.destroyed) return;
    if (this.busy()) {
      this.dialog().nativeElement.showModal?.();
      return;
    }
    this.closed.emit();
  }

  protected onPointerDown(event: MouseEvent): void {
    this.pressedOnBackdrop = event.target === this.dialog().nativeElement;
  }

  /** Clique no escurecido (fora da caixa) conta como fechar. */
  protected onClick(event: MouseEvent): void {
    const onBackdrop = event.target === this.dialog().nativeElement && this.pressedOnBackdrop;
    this.pressedOnBackdrop = false;
    if (onBackdrop) this.requestClose();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    dialogClosed();
    const dialog = this.dialog().nativeElement;
    if (dialog.open) dialog.close?.();
    if (this.trigger?.isConnected) this.trigger.focus();
  }
}
