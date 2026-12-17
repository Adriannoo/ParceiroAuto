import { AbstractControl, ValidationErrors, ValidatorFn } from '@angular/forms';

/** O mesmo formato que o servidor aceita: algo@dominio.tld, com TLD de 2+ letras. */
export const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[A-Za-z]{2,}$/;

export interface PasswordRule {
  key: 'length' | 'upper' | 'number' | 'symbol';
  label: string;
  test: (value: string) => boolean;
}

/** Regras da senha, na ordem em que aparecem para a pessoa. Iguais às do servidor. */
export const PASSWORD_RULES: readonly PasswordRule[] = [
  { key: 'length', label: '8 caracteres ou mais', test: (v) => v.length >= 8 },
  { key: 'upper', label: 'Uma letra maiúscula', test: (v) => /[A-Z]/.test(v) },
  { key: 'number', label: 'Um número', test: (v) => /\d/.test(v) },
  { key: 'symbol', label: 'Um símbolo (!@#…)', test: (v) => /[^A-Za-z0-9]/.test(v) },
];

export const strongPassword: ValidatorFn = (control: AbstractControl): ValidationErrors | null => {
  const value = String(control.value ?? '');
  if (!value) return null;
  const missing = PASSWORD_RULES.filter((rule) => !rule.test(value)).map((rule) => rule.key);
  return missing.length ? { weakPassword: missing } : null;
};

const COMMON_DOMAINS = [
  'gmail.com', 'hotmail.com', 'outlook.com', 'live.com', 'icloud.com',
  'yahoo.com', 'yahoo.com.br', 'uol.com.br', 'bol.com.br', 'terra.com.br',
];

/**
 * Sugere o domínio comum mais parecido quando a pessoa provavelmente errou a digitação
 * ("gmial.com" vira "gmail.com"). Não bloqueia: o domínio digitado pode existir.
 */
export function suggestEmail(email: string): string | null {
  const at = email.lastIndexOf('@');
  if (at < 1) return null;
  const domain = email.slice(at + 1).trim().toLowerCase();
  if (!domain.includes('.') || COMMON_DOMAINS.includes(domain)) return null;
  let best: string | null = null;
  let bestDistance = 3;
  for (const candidate of COMMON_DOMAINS) {
    const distance = editDistance(domain, candidate);
    if (distance < bestDistance) {
      best = candidate;
      bestDistance = distance;
    }
  }
  return best ? `${email.slice(0, at).trim()}@${best}` : null;
}

function editDistance(a: string, b: string): number {
  const row = Array.from({ length: b.length + 1 }, (_, j) => j);
  for (let i = 1; i <= a.length; i++) {
    let previous = row[0];
    row[0] = i;
    for (let j = 1; j <= b.length; j++) {
      const current = row[j];
      row[j] = Math.min(row[j] + 1, row[j - 1] + 1, previous + (a[i - 1] === b[j - 1] ? 0 : 1));
      previous = current;
    }
  }
  return row[b.length];
}
