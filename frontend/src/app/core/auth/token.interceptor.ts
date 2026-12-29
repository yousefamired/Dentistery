import { HttpErrorResponse, HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { catchError, of, switchMap, throwError } from 'rxjs';
import { AuthService } from './auth.service';

/**
 * JWT login (decision 0007): shows the access token with every request. The token lives only 5 minutes, so sooner or
 * later the server answers 401. Then this gets a new token and sends the same request once more, and the page never
 * notices. When there is no new token either, the 401 goes on to the session interceptor: back to the login page.
 *
 * A server that uses sessions gives no token. Then this changes nothing.
 */
export const tokenInterceptor: HttpInterceptorFn = (req, next) => {
  // Login, refresh and logout work with the refresh cookie, which the browser adds by itself.
  if (!req.url.startsWith('/api/') || req.url.startsWith('/api/auth/')) return next(req);

  const auth = inject(AuthService);
  const used = auth.accessToken;
  const send = () => {
    const token = auth.accessToken;
    return next(token ? req.clone({ setHeaders: { Authorization: `Bearer ${token}` } }) : req);
  };
  return send().pipe(
    catchError((err: unknown) => {
      if (!(err instanceof HttpErrorResponse && err.status === 401)) return throwError(() => err);
      // Another request may have brought a new token while this one was on its way.
      const renewed = auth.accessToken === used ? auth.refresh() : of(true);
      return renewed.pipe(switchMap((ok) => (ok ? send() : throwError(() => err))));
    }),
  );
};
