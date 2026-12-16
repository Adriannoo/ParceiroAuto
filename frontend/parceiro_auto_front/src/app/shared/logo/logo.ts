import { ChangeDetectionStrategy, Component } from '@angular/core';

/** Logo da marca desenhada em linha, para seguir o tema (claro/escuro). */
@Component({
  selector: 'app-logo',
  templateUrl: './logo.html',
  styleUrl: './logo.scss',
  changeDetection: ChangeDetectionStrategy.OnPush,
})
export class Logo {}
