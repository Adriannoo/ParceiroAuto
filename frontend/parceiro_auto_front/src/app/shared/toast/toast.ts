import { ChangeDetectionStrategy, Component, inject } from '@angular/core';
import { ToastService } from './toast.service';

@Component({
  selector: 'app-toast',
  template: `
    <div class="toast-region" role="status" aria-live="polite">
      @if (toasts.current(); as toast) {
        <div class="toast" [class.error]="toast.tone === 'error'">
          <span>{{ toast.text }}</span>
          <button type="button" class="link" (click)="toasts.dismiss()">Fechar</button>
        </div>
      }
    </div>
  `,
  styleUrl: './toast.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class ToastOutlet {
  protected toasts = inject(ToastService);
}
