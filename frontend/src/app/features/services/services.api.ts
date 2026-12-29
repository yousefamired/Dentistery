import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { TwoNames } from '../../core/util/format';

/** One thing the clinic does, with its usual price and time. */
export interface ClinicService extends TwoNames {
  id: number;
  defaultPrice: number;
  defaultMinutes: number;
  active: boolean;
}

export type ServiceRequest = Omit<ClinicService, 'id'>;

@Injectable({ providedIn: 'root' })
export class ServicesApi {
  private readonly http = inject(HttpClient);

  list(): Observable<ClinicService[]> {
    return this.http.get<ClinicService[]>('/api/services');
  }

  save(id: number | null, request: ServiceRequest): Observable<ClinicService> {
    return id === null
      ? this.http.post<ClinicService>('/api/services', request)
      : this.http.put<ClinicService>(`/api/services/${id}`, request);
  }
}
