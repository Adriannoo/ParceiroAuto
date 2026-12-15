export type MovementType = 'ENTRADA' | 'SAIDA';

export interface DailyBalance {
  date: string;
  balance: number;
}

export interface ForecastMovement {
  date: string;
  description: string;
  type: MovementType;
  value: number;
}

export interface AccountForecast {
  bankAccountId: number;
  bankName: string;
  defaultAccount: boolean;
  currentBalance: number;
  lowestBalance: number;
  lowestBalanceDate: string;
  firstNegativeDate: string | null;
  days: DailyBalance[];
  movements: ForecastMovement[];
}

export interface GeneratedTransaction {
  transactionId: number;
  description: string;
  type: MovementType;
  value: number;
  date: string;
  frequency: 'DAILY' | 'WEEKLY' | 'MONTHLY' | 'YEARLY';
}
