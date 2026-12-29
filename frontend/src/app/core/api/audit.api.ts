import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** VISIT holds the treatments of one visit, so a removed one can still be found. */
export type RecordType = 'SERVICE' | 'VISIT' | 'PLAN' | 'RECEIPT' | 'SUPPLY' | 'SALARY_TERMS' | 'PAYROLL'
  | 'EXPENSE' | 'RECURRING_EXPENSE';

export interface AuditEntry {
  id: number;
  changedByName: string;
  changedAt: string;
  /** Only the values that changed. Null = the record was new. */
  before: Record<string, unknown> | null;
  /** Null = the record was removed. */
  after: Record<string, unknown> | null;
}

/** Who changed what. Only the admin may read it. */
@Injectable({ providedIn: 'root' })
export class AuditApi {
  private readonly http = inject(HttpClient);

  ofRecord(type: RecordType, recordId: number): Observable<AuditEntry[]> {
    return this.http.get<AuditEntry[]>('/api/audit', { params: { type, recordId } });
  }
}
