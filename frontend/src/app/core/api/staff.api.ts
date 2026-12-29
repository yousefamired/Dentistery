import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Role } from './models';

export interface StaffMember {
  id: number;
  fullName: string;
  roles: Role[];
}

/** Active staff, for pickers such as "which dentist?". */
@Injectable({ providedIn: 'root' })
export class StaffApi {
  private readonly http = inject(HttpClient);

  list(role?: Role): Observable<StaffMember[]> {
    return this.http.get<StaffMember[]>('/api/staff', { params: role ? { role } : {} });
  }
}
