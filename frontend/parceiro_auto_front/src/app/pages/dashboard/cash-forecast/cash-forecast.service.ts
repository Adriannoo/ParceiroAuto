import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, map } from 'rxjs';
import { ApiResponse } from '../../../models/api-response.model';
import { environment } from '../../../../environments/environment';
import { AccountForecast, GeneratedTransaction } from './cash-forecast.model';

// Chamadas da previsao de saldo e dos lancamentos gerados pelas recorrencias.
@Injectable({ providedIn: 'root' })
export class CashForecastService {
  private http = inject(HttpClient);
  private readonly apiUrl = `${environment.apiUrl}/cash-forecast`;

  forecast(companyId: number, days = 90): Observable<AccountForecast[]> {
    return this.http
      .get<ApiResponse<AccountForecast[]>>(`${this.apiUrl}/company/${companyId}?days=${days}`)
      .pipe(map(response => response.dados));
  }

  generated(companyId: number, days = 7): Observable<GeneratedTransaction[]> {
    return this.http
      .get<ApiResponse<GeneratedTransaction[]>>(`${this.apiUrl}/company/${companyId}/generated?days=${days}`)
      .pipe(map(response => response.dados));
  }
}
