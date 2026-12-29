import { HttpClient } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, map, tap } from 'rxjs';

export type NotificationType =
  | 'BOOKING_PENDING' | 'BOOKING_ACCEPTED' | 'BOOKING_REJECTED' | 'NEEDS_RESCHEDULING'
  | 'PENDING_TOO_LONG' | 'RUNNING_LATE' | 'LOW_STOCK' | 'INSTRUMENT_BROKEN';

/** A type and its values, not a sentence, so each person reads it in their own language. */
export interface AppNotification {
  id: number;
  type: NotificationType;
  params: Record<string, string>;
  createdAt: string;
  readAt: string | null;
}

@Injectable({ providedIn: 'root' })
export class NotificationsApi {
  private readonly http = inject(HttpClient);
  private readonly count = signal(0);
  /** The number on the bell. */
  readonly unread = this.count.asReadonly();

  clear(): void {
    this.count.set(0);
  }

  list(): Observable<AppNotification[]> {
    return this.http.get<AppNotification[]>('/api/notifications').pipe(
      tap((all) => this.count.set(all.filter((n) => !n.readAt).length)),
    );
  }

  refreshUnread(): Observable<number> {
    return this.http.get<{ count: number }>('/api/notifications/unread-count').pipe(
      map((r) => r.count),
      tap((n) => this.count.set(n)),
    );
  }

  read(id: number): Observable<void> {
    return this.http.post<void>(`/api/notifications/${id}/read`, null).pipe(
      tap(() => this.count.update((n) => Math.max(0, n - 1))),
    );
  }

  /** `upTo` is the newest one on the screen, so one that arrives in this second stays unread. */
  readAll(upTo: number): Observable<void> {
    return this.http.post<void>('/api/notifications/read-all', { upTo }).pipe(tap(() => this.count.set(0)));
  }
}
