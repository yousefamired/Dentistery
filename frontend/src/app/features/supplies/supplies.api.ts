import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';

/** Something that runs out: gloves, anesthetic, filling material. */
export interface Supply {
  id: number;
  name: string;
  unit: string;
  quantity: number;
  lowStockLimit: number;
  low: boolean;
  active: boolean;
}

export interface SupplyRequest {
  name: string;
  unit: string;
  lowStockLimit: number;
  active: boolean;
}

export interface StockMovement {
  id: number;
  change: number;
  reason: string;
  byName: string;
  at: string;
}

export type InstrumentStatus = 'AVAILABLE' | 'IN_STERILIZATION' | 'BROKEN' | 'RETIRED';

/** One tool or device, followed on its own. */
export interface Instrument {
  id: number;
  name: string;
  status: InstrumentStatus;
  changedByName: string;
  changedAt: string;
}

export interface InstrumentChange {
  id: number;
  status: InstrumentStatus;
  byName: string;
  at: string;
}

/** Same moves as the state diagram in docs/architecture/05-states.md. */
export const NEXT_STATUSES: Record<InstrumentStatus, readonly InstrumentStatus[]> = {
  AVAILABLE: ['IN_STERILIZATION', 'BROKEN', 'RETIRED'],
  IN_STERILIZATION: ['AVAILABLE', 'BROKEN'],
  BROKEN: ['AVAILABLE', 'RETIRED'],
  RETIRED: [],
};

@Injectable({ providedIn: 'root' })
export class SuppliesApi {
  private readonly http = inject(HttpClient);

  list(): Observable<Supply[]> {
    return this.http.get<Supply[]>('/api/supplies');
  }

  add(request: SupplyRequest & { quantity: number }): Observable<Supply> {
    return this.http.post<Supply>('/api/supplies', request);
  }

  update(id: number, request: SupplyRequest): Observable<Supply> {
    return this.http.put<Supply>(`/api/supplies/${id}`, request);
  }

  use(id: number, quantity: number, reason: string): Observable<Supply> {
    return this.http.post<Supply>(`/api/supplies/${id}/use`, { quantity, reason });
  }

  restock(id: number, quantity: number, reason: string): Observable<Supply> {
    return this.http.post<Supply>(`/api/supplies/${id}/restock`, { quantity, reason });
  }

  movements(id: number): Observable<StockMovement[]> {
    return this.http.get<StockMovement[]>(`/api/supplies/${id}/movements`);
  }

  instruments(): Observable<Instrument[]> {
    return this.http.get<Instrument[]>('/api/instruments');
  }

  addInstrument(name: string): Observable<Instrument> {
    return this.http.post<Instrument>('/api/instruments', { name });
  }

  instrumentChanges(id: number): Observable<InstrumentChange[]> {
    return this.http.get<InstrumentChange[]>(`/api/instruments/${id}/changes`);
  }

  changeStatus(id: number, status: InstrumentStatus): Observable<Instrument> {
    return this.http.put<Instrument>(`/api/instruments/${id}/status`, { status });
  }
}
