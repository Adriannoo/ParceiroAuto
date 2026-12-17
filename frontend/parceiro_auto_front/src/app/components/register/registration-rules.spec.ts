import { FormControl } from '@angular/forms';

import { EMAIL_PATTERN, strongPassword, suggestEmail } from './registration-rules';

describe('Regras do cadastro', () => {
  it('senha forte pede 8+, maiúscula, número e símbolo, e diz o que falta', () => {
    expect(strongPassword(new FormControl('senha123'))).toEqual({ weakPassword: ['upper', 'symbol'] });
    expect(strongPassword(new FormControl('Se@1'))).toEqual({ weakPassword: ['length'] });
    expect(strongPassword(new FormControl('Senha@123'))).toBeNull();
    expect(strongPassword(new FormControl(''))).toBeNull();
  });

  it('e-mail precisa de domínio com terminação, como o servidor', () => {
    expect(EMAIL_PATTERN.test('ana@empresa.com.br')).toBe(true);
    expect(EMAIL_PATTERN.test('ana@empresa')).toBe(false);
    expect(EMAIL_PATTERN.test('ana empresa@x.com')).toBe(false);
  });

  it('sugere o domínio comum quando parece erro de digitação, e só nesse caso', () => {
    expect(suggestEmail('ana@gmial.com')).toBe('ana@gmail.com');
    expect(suggestEmail('ana@hotmal.com')).toBe('ana@hotmail.com');
    expect(suggestEmail('ana@outlok.com')).toBe('ana@outlook.com');
    expect(suggestEmail('ana@gmail.com')).toBeNull();
    expect(suggestEmail('ana@oficinadoze.com.br')).toBeNull();
    expect(suggestEmail('ana@')).toBeNull();
  });
});
