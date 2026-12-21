import { HttpClient } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { Permission, Role } from '../../core/api/models';
import { Lang } from '../../core/i18n/language.service';

/** Matches the backend's UserResponse. */
export interface UserRow {
  id: number;
  username: string;
  fullName: string;
  language: Lang;
  roles: Role[];
  permissions: Permission[];
  active: boolean;
  lockedUntil: string | null;
}

export interface CreateUserRequest {
  username: string;
  fullName: string;
  password: string;
  language: Lang;
  roles: Role[];
  permissions: Permission[];
}

export interface UpdateUserRequest {
  fullName: string;
  language: Lang;
  roles: Role[];
  permissions: Permission[];
  active: boolean;
}

@Injectable({ providedIn: 'root' })
export class UsersApi {
  private readonly http = inject(HttpClient);

  list(): Observable<UserRow[]> {
    return this.http.get<UserRow[]>('/api/users');
  }

  create(request: CreateUserRequest): Observable<UserRow> {
    return this.http.post<UserRow>('/api/users', request);
  }

  update(id: number, request: UpdateUserRequest): Observable<UserRow> {
    return this.http.put<UserRow>(`/api/users/${id}`, request);
  }

  resetPassword(id: number, newPassword: string): Observable<void> {
    return this.http.post<void>(`/api/users/${id}/password-reset`, { newPassword });
  }

  /** The update body that keeps everything as it is except what the caller overrides. */
  static asUpdate(user: UserRow, changes: Partial<UpdateUserRequest> = {}): UpdateUserRequest {
    return {
      fullName: user.fullName,
      language: user.language,
      roles: user.roles,
      permissions: user.permissions,
      active: user.active,
      ...changes,
    };
  }
}
