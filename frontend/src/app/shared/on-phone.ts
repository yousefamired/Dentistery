import { BreakpointObserver, Breakpoints } from '@angular/cdk/layout';
import { Signal, inject } from '@angular/core';
import { toSignal } from '@angular/core/rxjs-interop';
import { map } from 'rxjs';

/** True on a small screen. Follows the screen when it changes, for example when a phone is turned. */
export function onPhone(): Signal<boolean> {
  return toSignal(inject(BreakpointObserver).observe(Breakpoints.Handset).pipe(map((r) => r.matches)), { initialValue: false });
}
