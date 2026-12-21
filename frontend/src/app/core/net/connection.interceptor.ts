import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { tap } from 'rxjs';
import { ConnectionStatusService } from './connection-status.service';

/** Status 0 = the request never got an answer (no network / server down). Anything else = server reachable. */
export const connectionInterceptor: HttpInterceptorFn = (req, next) => {
  const status = inject(ConnectionStatusService);
  return next(req).pipe(
    tap({
      next: () => status.setOnline(true),
      error: (err: unknown) => status.setOnline(!(err instanceof HttpErrorResponse && err.status === 0)),
    }),
  );
};
