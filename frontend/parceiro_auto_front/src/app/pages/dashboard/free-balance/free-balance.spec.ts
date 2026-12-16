import { ComponentFixture, TestBed } from '@angular/core/testing';
import { Subject, of, throwError } from 'rxjs';
import { FreeBalance, parseMoney } from './free-balance';
import { OwnerToolsService } from '../../owner-tools/owner-tools.service';
import { FreeBalance as FreeBalanceData, TaxSetting } from '../../owner-tools/owner-tools.model';
import { todayIso } from '../../../shared/format';

const month = todayIso().slice(0, 7);

const summary: FreeBalanceData = {
  bankBalance: 8760,
  taxReserved: 1920,
  freeBalance: 6840,
  taxConfigured: true,
  dues: [
    { competence: month, dueDate: '2099-01-20', amount: 1920 },
    { competence: '2099-01', dueDate: '2099-02-20', amount: 300 },
    { competence: '2000-01', dueDate: '2000-02-20', amount: 0 },
  ],
  lowestFreeBalance: 410,
  lowestFreeDate: '2027-01-05',
};

const configured: TaxSetting = { configured: true, mode: 'PERCENTUAL', amount: 6, dueDay: 20, paidThrough: null };

describe('FreeBalance', () => {
  let fixture: ComponentFixture<FreeBalance>;
  let service: Record<string, ReturnType<typeof vi.fn>>;

  async function render(): Promise<HTMLElement> {
    await TestBed.configureTestingModule({
      imports: [FreeBalance],
      providers: [{ provide: OwnerToolsService, useValue: service }],
    }).compileComponents();
    fixture = TestBed.createComponent(FreeBalance);
    fixture.componentRef.setInput('companyId', 7);
    fixture.detectChanges();
    await fixture.whenStable();
    fixture.detectChanges();
    return fixture.nativeElement as HTMLElement;
  }

  beforeEach(() => {
    service = {
      freeBalance: vi.fn(() => of(summary)),
      taxSetting: vi.fn(() => of(configured)),
      saveTaxSetting: vi.fn(() => of(configured)),
      markTaxPaid: vi.fn(() => of(configured)),
      simulate: vi.fn(),
    };
  });

  it('mostra o saldo livre, o imposto guardado e so os DAS do mes que ja comecou', async () => {
    const element = await render();

    expect(element.querySelector('.big')?.textContent).toContain('6.840,00');
    expect(element.textContent).toContain('1.920,00 guardados para o DAS');
    expect(element.querySelectorAll('.dues li').length).toBe(1);
    expect(fixture.componentInstance.heroParts()).toEqual({ sign: '', int: '6.840', cents: ',00' });
    expect(element.querySelector('.tax-form')).toBeNull();
  });

  it('quando o saldo muda, conta até o valor novo e mostra a diferença', async () => {
    const original = window.matchMedia;
    window.matchMedia = vi.fn(() => ({ matches: false })) as unknown as typeof window.matchMedia;
    let frame: FrameRequestCallback | undefined;
    const raf = vi.spyOn(window, 'requestAnimationFrame').mockImplementation((cb) => { frame = cb; return 1; });
    try {
      const element = await render();
      service['freeBalance'] = vi.fn(() => of({ ...summary, bankBalance: 8640, freeBalance: 6720 }));
      fixture.componentInstance.load();
      fixture.detectChanges();

      expect(element.querySelector('.delta')?.textContent).toBe('− 120,00');
      expect(element.querySelector('.sum dd')?.classList).toContain('tick-down');
      expect(fixture.componentInstance.heroParts().int).toBe('6.840');

      frame!(performance.now() + 1000);
      fixture.detectChanges();
      expect(fixture.componentInstance.heroParts().int).toBe('6.720');

      // Sem quadros (aba em segundo plano), o valor final chega mesmo assim.
      service['freeBalance'] = vi.fn(() => of({ ...summary, freeBalance: 6000 }));
      vi.useFakeTimers();
      fixture.componentInstance.load();
      vi.advanceTimersByTime(800);
      vi.useRealTimers();
      expect(fixture.componentInstance.heroParts().int).toBe('6.000');
    } finally {
      raf.mockRestore();
      window.matchMedia = original;
    }
  });

  it('trocando de empresa, a resposta antiga não sobrescreve a nova nem conta entre empresas', async () => {
    const element = await render();
    const slow = new Subject<FreeBalanceData>();
    service['freeBalance'] = vi.fn((id: number) => (id === 8 ? slow : of({ ...summary, freeBalance: 900 })));

    fixture.componentRef.setInput('companyId', 8);
    fixture.detectChanges();
    expect(fixture.componentInstance.summary()).toBeNull();
    fixture.componentRef.setInput('companyId', 9);
    fixture.detectChanges();
    await fixture.whenStable();

    slow.next({ ...summary, freeBalance: 111 });
    slow.complete();
    fixture.detectChanges();
    expect(fixture.componentInstance.heroParts().int).toBe('900');
    expect(element.querySelector('.delta')).toBeNull();
  });

  it('marca o DAS como pago e recarrega', async () => {
    const element = await render();

    (element.querySelector('.dues button') as HTMLButtonElement).click();

    expect(service['markTaxPaid']).toHaveBeenCalledWith(7, month);
    expect(service['freeBalance']).toHaveBeenCalledTimes(2);
  });

  it('sem DAS informado abre o formulario e salva valor fixo do MEI', async () => {
    service['taxSetting'] = vi.fn(() => of({ configured: false, mode: 'FIXO', amount: null, dueDay: 20, paidThrough: null }));
    service['freeBalance'] = vi.fn(() => of({ ...summary, taxConfigured: false, taxReserved: 0, dues: [] }));
    const element = await render();
    const component = fixture.componentInstance;

    expect(element.querySelector('.tax-form')).not.toBeNull();
    component.amount.set('86,05');
    component.saveSetting();
    expect(service['saveTaxSetting']).toHaveBeenCalledWith(7, { mode: 'FIXO', amount: 86.05, dueDay: 20 });

    component.dueDay.set('31');
    component.saveSetting();
    expect(component.error()).toContain('vencimento entre 1 e 28');
  });

  it('responde se o gasto cabe e quando passa a caber', async () => {
    await render();
    const component = fixture.componentInstance;
    service['simulate'].mockReturnValueOnce(of({ fits: true, value: 3000, date: '2026-12-20', lowestBalance: 410,
      lowestDate: '2027-01-05', firstNegativeDate: null, earliestFitDate: '2026-12-20' }));

    component.spendValue.set('3.000');
    component.spendDate.set('2026-12-20');
    component.ask();
    expect(service['simulate']).toHaveBeenCalledWith(7, 3000, '2026-12-20');
    expect(component.answerText()).toContain('Pode.');
    expect(component.answerParts().head).toBe('Pode.');

    service['simulate'].mockReturnValueOnce(of({ fits: false, value: 6000, date: '2026-12-20', lowestBalance: -2590,
      lowestDate: '2027-01-05', firstNegativeDate: '2027-01-05', earliestFitDate: '2026-12-28' }));
    component.ask();
    expect(component.answerText()).toContain('fica negativo em 05/01 e chega a -R$');
    expect(component.answerText()).toContain('Cabe a partir de 28/12');
    expect(component.answerParts().head).toBe('Agora não:');

    service['simulate'].mockReturnValueOnce(of({ fits: false, value: 90000, date: '2026-12-20', lowestBalance: -80000,
      lowestDate: '2027-01-05', firstNegativeDate: null, earliestFitDate: null }));
    component.ask();
    expect(component.answerText()).toContain('Não cabe nos próximos 90 dias');

    service['simulate'].mockReturnValueOnce(throwError(() => new Error('400')));
    component.ask();
    expect(component.error()).toContain('próximos 90 dias');

    component.spendValue.set('abc');
    component.ask();
    expect(component.error()).toContain('Informe o valor');
  });

  it('mostra erro quando o calculo falha e le valores em reais', async () => {
    service['freeBalance'] = vi.fn(() => throwError(() => new Error('500')));
    const element = await render();

    expect(element.textContent).toContain('Não foi possível calcular o saldo livre.');
    expect(fixture.componentInstance.heroParts()).toEqual({ sign: '', int: '0', cents: ',00' });
    expect(fixture.componentInstance.answerParts()).toEqual({ head: '', rest: '' });
    expect(fixture.componentInstance.answerText()).toBe('');
    expect(parseMoney('R$ 1.200,50')).toBe(1200.5);
    expect(parseMoney('1200.50')).toBe(1200.5);
    expect(parseMoney('3.000')).toBe(3000);
    expect(parseMoney('x')).toBeNull();
  });
});
