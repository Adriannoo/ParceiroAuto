import { PaymentMethod, TransactionType } from '../transactions/transaction.model';

export type TaxMode = 'FIXO' | 'PERCENTUAL';

export interface TaxSetting {
  configured: boolean;
  mode: TaxMode;
  amount: number | null;
  dueDay: number;
  paidThrough: string | null;
}

export interface TaxSettingRequest {
  mode: TaxMode;
  amount: number;
  dueDay: number;
}

export interface TaxDue {
  competence: string;
  dueDate: string;
  amount: number;
}

export interface FreeBalance {
  bankBalance: number;
  taxReserved: number;
  freeBalance: number;
  taxConfigured: boolean;
  dues: TaxDue[];
  lowestFreeBalance: number | null;
  lowestFreeDate: string | null;
}

export interface SpendAnswer {
  fits: boolean;
  value: number;
  date: string;
  lowestBalance: number;
  lowestDate: string;
  firstNegativeDate: string | null;
  earliestFitDate: string | null;
}

export type HintKind = 'FALTA_RECORRENCIA' | 'DUPLICADO' | 'SINAL_TROCADO' | 'CONFERIR_LANCAMENTO';

export interface ReconcileHint {
  kind: HintKind;
  description: string;
  value: number;
  date: string | null;
  transactionId: number | null;
}

export interface ReconcileResult {
  bankAccountId: number;
  systemBalance: number;
  realBalance: number;
  difference: number;
  hints: ReconcileHint[];
}

export interface QuickEntryDraft {
  description: string | null;
  value: number | null;
  date: string;
  type: TransactionType;
  method: PaymentMethod;
  bankAccountId: number | null;
  bankName: string | null;
  transactionCategoryId: number | null;
  categoryName: string | null;
  missing: string[];
}

export interface StatementItem {
  date: string;
  description: string;
  type: TransactionType;
  value: number;
  status: 'ENCONTRADO' | 'NOVO';
  transactionId: number | null;
  transactionCategoryId: number | null;
  categoryName: string | null;
  method: PaymentMethod | null;
}

export interface StatementResult {
  bankAccountId: number;
  read: number;
  found: number;
  items: StatementItem[];
}
