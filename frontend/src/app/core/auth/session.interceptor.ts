import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { Router } from '@angular/router';
import { tap } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * A 401 while someone is logged in means the server ended their session: an admin deactivated them,
 * changed their access or reset their password, or it timed out. Send them to the login page instead
 * of showing "Something went wrong" on every click. Login itself and the startup "who am I?" check
 * answer 401 normally, so they are left alone.
 */
export const sessionInterceptor: HttpInterceptorFn = (req, next) => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return next(req).pipe(
    tap({
      error: (err: unknown) => {
        const ownCheck = req.url.startsWith('/api/auth/') || (req.method === 'GET' && req.url === '/api/me');
        if (err instanceof HttpErrorResponse && err.status === 401 && !ownCheck && auth.me()) {
          auth.endSession();
          void router.navigateByUrl('/login');
        }
      },
    }),
  );
};
