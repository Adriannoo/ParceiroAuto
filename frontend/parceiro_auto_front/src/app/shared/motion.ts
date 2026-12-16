/** Sem suporte a media query (testes, navegador antigo) conta como "menos movimento". */
export function prefersReducedMotion(): boolean {
  return typeof window.matchMedia !== 'function' || window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

/** Duração da saída de um item antes de ele sumir da lista. */
export const LEAVE_MS = 200;
