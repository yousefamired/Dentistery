import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TwoNames } from '../../core/util/format';

export interface MyActivity {
  month: string;
  completed: number;
  cancelled: number;
  noShow: number;
  newPatients: number;
  returningPatients: number;
  treatments: { service: TwoNames; count: number }[];
  /** Missing for a dentist who may not see money. */
  revenue?: number;
}

export interface Revenue {
  total: number;
  receipts: number;
  byMonth: { month: string; total: number }[];
  byDentist: { dentistId: number; dentistName: string; total: number }[];
}

@Injectable({ providedIn: 'root' })
export class ReportsApi {
  private readonly http = inject(HttpClient);

  myActivity(month: string): Observable<MyActivity> {
    return this.http.get<MyActivity>('/api/reports/my-activity', { params: { month } });
  }

  revenue(from: string, to: string): Observable<Revenue> {
    return this.http.get<Revenue>('/api/reports/revenue', { params: { from, to } });
  }
}
