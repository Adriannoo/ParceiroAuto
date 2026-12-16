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

let nextId = 0;

/**
 * Janela modal do app, sobre o <dialog> nativo: fecha com Esc e no clique fora,
 * prende o foco dentro dela e devolve o foco a quem a abriu.
 * Uso: dentro de um @if, para abrir ao criar e fechar ao destruir.
 */
@Component({
  selector: 'app-dialog',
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

  constructor() {
    afterNextRender(() => {
      const dialog = this.dialog().nativeElement;
      document.documentElement.classList.add('dialog-open');
      dialog.showModal?.();
      const field = dialog.querySelector<HTMLElement>('[autofocus], input, select, textarea');
      (field ?? dialog.querySelector<HTMLElement>('.btn-close'))?.focus();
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

  /** Clique no escurecido (fora da caixa) conta como fechar. */
  protected onClick(event: MouseEvent): void {
    if (event.target === this.dialog().nativeElement) this.requestClose();
  }

  ngOnDestroy(): void {
    document.documentElement.classList.remove('dialog-open');
    const dialog = this.dialog().nativeElement;
    if (dialog.open) dialog.close?.();
    if (this.trigger?.isConnected) this.trigger.focus();
  }
}
