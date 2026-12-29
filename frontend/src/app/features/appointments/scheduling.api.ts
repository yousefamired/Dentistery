import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Weekday } from '../../core/util/dates';
import { TwoNames } from '../../core/util/format';

export type BookingStatus =
  | 'PENDING' | 'CONFIRMED' | 'REJECTED' | 'ARRIVED' | 'IN_TREATMENT' | 'COMPLETED'
  | 'NO_SHOW' | 'CANCELLED' | 'NEEDS_RESCHEDULING';

/** A booking, and later the visit it becomes. */
export interface Booking {
  id: number;
  patientId: number;
  patientName: string;
  patientPhone: string;
  dentistId: number;
  dentistName: string;
  serviceId: number;
  service: TwoNames;
  /** Planned start in clinic time: "2026-12-29T10:30". */
  start: string;
  /** Planned length. */
  minutes: number;
  status: BookingStatus;
  actualStart: string | null;
  actualEnd: string | null;
  lateCancellation: boolean;
  createdByName: string;
}

export interface TimeRange {
  from: string;
  to: string;
}

export interface CalendarDay {
  date: string;
  dentistId: number;
  hours: TimeRange[];
}

export interface Calendar {
  days: CalendarDay[];
  bookings: Booking[];
}

export type Week = Record<Weekday, TimeRange[]>;

export interface Schedule {
  userId: number;
  /** The normal week on the first day asked for. */
  week: Week;
  /** A new normal week that starts later, if there is one. */
  next: { effectiveFrom: string; week: Week } | null;
  days: { date: string; hours: TimeRange[]; exception: boolean }[];
  /** Only dentists have it. */
  autoAccept: boolean | null;
}

/** What a change of hours does to existing bookings. With dryRun nothing is saved yet. */
export interface HoursChange {
  clashes: Booking[];
}

export interface BookingRequest {
  patientId: number;
  dentistId: number;
  serviceId: number;
  start: string;
  minutes: number;
}

export type VisitStep = 'arrive' | 'start' | 'complete' | 'no-show';
export type BookingAnswer = 'accept' | 'reject' | 'cancel';

@Injectable({ providedIn: 'root' })
export class SchedulingApi {
  private readonly http = inject(HttpClient);

  calendar(from: string, to: string, dentistId?: number | null): Observable<Calendar> {
    return this.http.get<Calendar>('/api/calendar', { params: { from, to, ...(dentistId ? { dentistId } : {}) } });
  }

  /** Bookings that wait for someone: no answer yet, or a new time is needed. */
  waiting(): Observable<Booking[]> {
    return this.http.get<Booking[]>('/api/bookings/waiting');
  }

  /** Visits of earlier days that are still "in treatment", because nobody pressed "finish". */
  unfinished(): Observable<Booking[]> {
    return this.http.get<Booking[]>('/api/visits/unfinished');
  }

  booking(id: number): Observable<Booking> {
    return this.http.get<Booking>(`/api/bookings/${id}`);
  }

  /** Start times that fit, such as ["10:00", "10:15"]. `except` is the booking being moved: its own time counts as free. */
  freeTimes(dentistId: number, date: string, minutes: number, except?: number): Observable<string[]> {
    return this.http.get<string[]>('/api/free-times', {
      params: { dentistId, date, minutes, ...(except ? { except } : {}) },
    });
  }

  book(request: BookingRequest): Observable<Booking> {
    return this.http.post<Booking>('/api/bookings', request);
  }

  walkIn(request: Omit<BookingRequest, 'start'>): Observable<Booking> {
    return this.http.post<Booking>('/api/bookings/walk-in', request);
  }

  move(id: number, request: { start: string; minutes: number }): Observable<Booking> {
    return this.http.put<Booking>(`/api/bookings/${id}/time`, request);
  }

  answer(id: number, answer: BookingAnswer): Observable<Booking> {
    return this.http.post<Booking>(`/api/bookings/${id}/${answer}`, null);
  }

  step(id: number, step: VisitStep): Observable<Booking> {
    return this.http.post<Booking>(`/api/visits/${id}/${step}`, null);
  }

  schedule(userId: number, from: string, to: string): Observable<Schedule> {
    return this.http.get<Schedule>(`/api/schedules/${userId}`, { params: { from, to } });
  }

  changeWeek(userId: number, request: { effectiveFrom: string; week: Week }, dryRun: boolean): Observable<HoursChange> {
    return this.http.put<HoursChange>(`/api/schedules/${userId}/weekly`, request, { params: { dryRun } });
  }

  /** No hours = a day off. */
  changeDay(userId: number, date: string, hours: TimeRange[], dryRun: boolean): Observable<HoursChange> {
    return this.http.put<HoursChange>(`/api/schedules/${userId}/exceptions/${date}`, { hours }, { params: { dryRun } });
  }

  /** Back to the normal week on that date. */
  clearDay(userId: number, date: string, dryRun: boolean): Observable<HoursChange> {
    return this.http.delete<HoursChange>(`/api/schedules/${userId}/exceptions/${date}`, { params: { dryRun } });
  }

  setAutoAccept(autoAccept: boolean): Observable<void> {
    return this.http.put<void>('/api/schedules/me/auto-accept', { autoAccept });
  }
}
