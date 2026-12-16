import { ChangeDetectionStrategy, Component, computed, inject, input } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { openDialogs } from '../dialog/dialog-state';
import { ToastService } from './toast.service';

/**
 * Mostra o aviso atual. O da raiz do app some enquanto há janela modal aberta,
 * porque ela deixa a página inerte; a janela mostra o mesmo aviso dentro dela.
 */
@Component({
  selector: 'app-toast',
  template: `
    <div class="toast-region" role="status" aria-live="polite">
      @if (visible() && toasts.current(); as toast) {
        @if (toast.tone === 'info') {
          <ng-container *ngTemplateOutlet="box; context: { $implicit: toast }" />
        }
      }
    </div>
    <div class="toast-region" role="alert">
      @if (visible() && toasts.current(); as toast) {
        @if (toast.tone === 'error') {
          <ng-container *ngTemplateOutlet="box; context: { $implicit: toast }" />
        }
      }
    </div>

    <ng-template #box let-toast>
      <div
        class="toast"
        [class.error]="toast.tone === 'error'"
        (mouseenter)="toasts.pause()"
        (mouseleave)="toasts.resume()"
        (focusin)="toasts.pause()"
        (focusout)="toasts.resume()">
        <span>{{ toast.text }}</span>
        <button type="button" class="link" (click)="toasts.dismiss()">Fechar</button>
      </div>
    </ng-template>
  `,
  imports: [NgTemplateOutlet],
  styleUrl: './toast.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ToastOutlet {
  protected toasts = inject(ToastService);
  /** Dentro de uma janela modal: aparece mesmo com a janela aberta. */
  inDialog = input(false);
  protected visible = computed(() => this.inDialog() || openDialogs() === 0);
}
