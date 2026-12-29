import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TwoNames } from '../../core/util/format';

export type ReceiptStatus = 'DRAFT' | 'PAID' | 'CANCELLED';
export type DiscountType = 'NONE' | 'PERCENT' | 'AMOUNT';
export type PaymentMethod = 'CASH' | 'CARD';

export interface ReceiptLine {
  id: number;
  service: TwoNames;
  tooth: string | null;
  price: number;
  /** Only sent to people who may see the clinic's money. */
  defaultPrice?: number;
  priceChangedByName?: string | null;
}

/** All sums come from the server. The screen never works out money itself. */
export interface Receipt {
  id: number;
  /** Given when the receipt is issued. A draft has none. */
  number: string | null;
  bookingId: number;
  patientId: number;
  patientName: string;
  dentistName: string;
  status: ReceiptStatus;
  lines: ReceiptLine[];
  discountType: DiscountType;
  discountValue: number;
  taxRatePercent: number;
  subtotal: number;
  discountAmount: number;
  taxAmount: number;
  total: number;
  method: PaymentMethod | null;
  issuedById: number | null;
  issuedByName: string | null;
  issuedAt: string | null;
  cancelReason: string | null;
}

export interface ReceiptEdit {
  lines: { id: number; price: number }[];
  discountType: DiscountType;
  discountValue: number;
  taxRatePercent: number;
}

export interface MyCash {
  date: string;
  cashTotal: number;
  cardTotal: number;
  payments: {
    receiptId: number;
    receiptNumber: string;
    patientName: string;
    amount: number;
    method: PaymentMethod;
    receivedAt: string;
    /** The receipt was cancelled, so this amount is not in the totals. */
    cancelled: boolean;
  }[];
}

/** A finished visit that nobody has paid for yet. */
export interface ToCollect {
  bookingId: number;
  patientName: string;
  dentistName: string;
  start: string;
}

@Injectable({ providedIn: 'root' })
export class ReceiptsApi {
  private readonly http = inject(HttpClient);

  /** Opens the draft of a visit, or makes one, filled with what was done in the visit. */
  draft(bookingId: number): Observable<Receipt> {
    return this.http.post<Receipt>('/api/receipts', { bookingId });
  }

  /** Finished visits of the last 30 days without a paid receipt. */
  toCollect(): Observable<ToCollect[]> {
    return this.http.get<ToCollect[]>('/api/receipts/to-collect');
  }

  open(id: number): Observable<Receipt> {
    return this.http.get<Receipt>(`/api/receipts/${id}`);
  }

  edit(id: number, request: ReceiptEdit): Observable<Receipt> {
    return this.http.put<Receipt>(`/api/receipts/${id}`, request);
  }

  /** `total` is what the person saw. If the server has another total, it refuses. */
  issue(id: number, method: PaymentMethod, total: number): Observable<Receipt> {
    return this.http.post<Receipt>(`/api/receipts/${id}/issue`, { method, total });
  }

  cancel(id: number, reason: string): Observable<Receipt> {
    return this.http.post<Receipt>(`/api/receipts/${id}/cancel`, { reason });
  }

  ofPatient(patientId: number): Observable<Receipt[]> {
    return this.http.get<Receipt[]>(`/api/patients/${patientId}/receipts`);
  }

  list(from: string, to: string): Observable<Receipt[]> {
    return this.http.get<Receipt[]>('/api/receipts', { params: { from, to } });
  }

  mine(date: string): Observable<MyCash> {
    return this.http.get<MyCash>('/api/cash/mine', { params: { date } });
  }
}
