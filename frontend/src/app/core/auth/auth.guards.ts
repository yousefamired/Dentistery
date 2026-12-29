import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { map } from 'rxjs';
import { Access } from './access';
import { AuthService } from './auth.service';

/** Only for a nicer experience: sends people to the right page. The backend is the real gatekeeper. */
export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  if (auth.me()) return true;
  return auth.loadMe().pipe(map((me) => (me ? true : router.createUrlTree(['/login']))));
};

export function accessGuard(access: Access): CanActivateFn {
  return () => {
    const auth = inject(AuthService);
    const router = inject(Router);
    const decide = () => (auth.can(access) ? true : router.createUrlTree(['/']));
    if (auth.me()) return decide();
    return auth.loadMe().pipe(map((me) => (me ? decide() : router.createUrlTree(['/login']))));
  };
}
