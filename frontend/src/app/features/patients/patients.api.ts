import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TwoNames } from '../../core/util/format';
import { BookingStatus } from '../appointments/scheduling.api';

export interface Patient {
  id: number;
  fullName: string;
  phone: string;
  birthDate: string | null;
  notes: string;
  /** Allergies, conditions, medicines. They come with every patient, so no screen can forget them. */
  alerts: string[];
}

export interface PatientRequest {
  fullName: string;
  phone: string;
  birthDate: string | null;
  notes: string;
}

export interface Treatment {
  id: number;
  bookingId: number;
  serviceId: number;
  service: TwoNames;
  /** FDI number such as "36", or null when the work is not about one tooth. */
  tooth: string | null;
  notes: string;
  recordedByName: string;
}

export interface HistoryVisit {
  bookingId: number;
  start: string;
  status: BookingStatus;
  lateCancellation: boolean;
  dentistName: string;
  treatments: Treatment[];
  /** The paid receipt of this visit, if there is one. */
  receipt: { id: number; number: string } | null;
}

export type PlanStatus = 'ACTIVE' | 'DONE' | 'STOPPED';

export interface TreatmentPlan {
  id: number;
  dentistName: string;
  description: string;
  status: PlanStatus;
  createdAt: string;
}

export interface TreatmentRequest {
  serviceId: number;
  tooth: string | null;
  notes: string;
}

@Injectable({ providedIn: 'root' })
export class PatientsApi {
  private readonly http = inject(HttpClient);

  /** By name or phone. An empty search gives the newest patients. */
  search(search: string): Observable<Patient[]> {
    return this.http.get<Patient[]>('/api/patients', { params: { search } });
  }

  open(id: number): Observable<Patient> {
    return this.http.get<Patient>(`/api/patients/${id}`);
  }

  add(request: PatientRequest & { alerts: string[] }): Observable<Patient> {
    return this.http.post<Patient>('/api/patients', request);
  }

  update(id: number, request: PatientRequest): Observable<Patient> {
    return this.http.put<Patient>(`/api/patients/${id}`, request);
  }

  changeAlerts(id: number, alerts: string[]): Observable<Patient> {
    return this.http.put<Patient>(`/api/patients/${id}/alerts`, { alerts });
  }

  history(id: number): Observable<HistoryVisit[]> {
    return this.http.get<HistoryVisit[]>(`/api/patients/${id}/history`);
  }

  plans(id: number): Observable<TreatmentPlan[]> {
    return this.http.get<TreatmentPlan[]>(`/api/patients/${id}/plans`);
  }

  addPlan(patientId: number, description: string): Observable<TreatmentPlan> {
    return this.http.post<TreatmentPlan>(`/api/patients/${patientId}/plans`, { description });
  }

  updatePlan(id: number, request: { description: string; status: PlanStatus }): Observable<TreatmentPlan> {
    return this.http.put<TreatmentPlan>(`/api/plans/${id}`, request);
  }

  treatments(bookingId: number): Observable<Treatment[]> {
    return this.http.get<Treatment[]>(`/api/visits/${bookingId}/treatments`);
  }

  addTreatment(bookingId: number, request: TreatmentRequest): Observable<Treatment> {
    return this.http.post<Treatment>(`/api/visits/${bookingId}/treatments`, request);
  }

  updateTreatment(id: number, request: TreatmentRequest): Observable<Treatment> {
    return this.http.put<Treatment>(`/api/treatments/${id}`, request);
  }

  removeTreatment(id: number): Observable<void> {
    return this.http.delete<void>(`/api/treatments/${id}`);
  }
}
