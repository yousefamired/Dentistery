import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface SalaryTerms {
  monthlySalary: number;
  daysPerWeek: number;
  hoursPerDay: number;
  effectiveFrom: string;
}

/** A receptionist or assistant. `terms` is null until someone sets the salary. */
export interface EmployeeTerms {
  userId: number;
  fullName: string;
  terms: SalaryTerms | null;
}

export interface PayrollRow {
  userId: number;
  fullName: string;
  monthlySalary: number;
  hourPrice: number;
  extraHours: number;
  missingHours: number;
  finalSalary: number;
}

export interface PayrollMonth {
  month: string;
  overtimeMultiplier: number;
  total: number;
  rows: PayrollRow[];
}

@Injectable({ providedIn: 'root' })
export class PayrollApi {
  private readonly http = inject(HttpClient);

  terms(): Observable<EmployeeTerms[]> {
    return this.http.get<EmployeeTerms[]>('/api/payroll/terms');
  }

  changeTerms(userId: number, terms: SalaryTerms): Observable<EmployeeTerms> {
    return this.http.put<EmployeeTerms>(`/api/payroll/terms/${userId}`, terms);
  }

  month(month: string): Observable<PayrollMonth> {
    return this.http.get<PayrollMonth>(`/api/payroll/months/${month}`);
  }

  enterHours(month: string, userId: number, hours: { extraHours: number; missingHours: number }): Observable<PayrollRow> {
    return this.http.put<PayrollRow>(`/api/payroll/months/${month}/${userId}`, hours);
  }
}
