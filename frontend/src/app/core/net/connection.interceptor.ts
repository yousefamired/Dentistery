import { HttpErrorResponse, HttpEventType, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { tap } from 'rxjs';
import { ConnectionStatusService } from './connection-status.service';

/** Status 0 = the request never got an answer (no network / server down). Anything else = server reachable. */
export const connectionInterceptor: HttpInterceptorFn = (req, next) => {
  const status = inject(ConnectionStatusService);
  return next(req).pipe(
    tap({
      // The first event is only "request sent": it proves nothing yet. It also comes while Angular may be
      // drawing the page (translations load from there), when changing a signal is not allowed (NG0600).
      next: (event) => {
        if (event.type !== HttpEventType.Sent) status.setOnline(true);
      },
      error: (err: unknown) => status.setOnline(!(err instanceof HttpErrorResponse && err.status === 0)),
    }),
  );
};
