import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

export interface Expense {
  id: number;
  name: string;
  amount: number;
  /** Came from the list of monthly costs. False = only this month. */
  recurring: boolean;
}

export interface ExpenseMonth {
  month: string;
  total: number;
  items: Expense[];
}

export interface RecurringExpense {
  id: number;
  name: string;
  usualAmount: number;
  active: boolean;
}

@Injectable({ providedIn: 'root' })
export class ExpensesApi {
  private readonly http = inject(HttpClient);

  month(month: string): Observable<ExpenseMonth> {
    return this.http.get<ExpenseMonth>(`/api/expenses/months/${month}`);
  }

  add(month: string, request: { name: string; amount: number }): Observable<Expense> {
    return this.http.post<Expense>(`/api/expenses/months/${month}`, request);
  }

  update(id: number, request: { name: string; amount: number }): Observable<Expense> {
    return this.http.put<Expense>(`/api/expenses/${id}`, request);
  }

  recurring(): Observable<RecurringExpense[]> {
    return this.http.get<RecurringExpense[]>('/api/expenses/recurring');
  }

  saveRecurring(id: number | null, request: Omit<RecurringExpense, 'id'>): Observable<RecurringExpense> {
    return id === null
      ? this.http.post<RecurringExpense>('/api/expenses/recurring', request)
      : this.http.put<RecurringExpense>(`/api/expenses/recurring/${id}`, request);
  }
}
