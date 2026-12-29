import { DestroyRef, Signal, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed, toObservable } from '@angular/core/rxjs-interop';
import { Observable, catchError, map, of, switchMap } from 'rxjs';
import { UiError, toUiError } from '../api/ui-error';

export interface LiveData<T> {
  /** The last answer, or undefined while the first one is on its way. */
  readonly value: Signal<T | undefined>;
  readonly loading: Signal<boolean>;
  readonly error: Signal<UiError | null>;
  /** Asks the server again and keeps showing the old answer until the new one arrives. */
  reload(): void;
  /** Puts an answer we already have (for example from a save) on the screen. */
  set(value: T): void;
}

/**
 * Loads something from the server and loads it again whenever the question changes, for example another day.
 * If the question changes while an answer is on its way, the old answer is dropped, so a slow
 * answer for Monday can never appear under Tuesday.
 */
export function liveData<Q, T>(question: () => Q, ask: (question: Q) => Observable<T>): LiveData<T> {
  const value = signal<T | undefined>(undefined);
  const loading = signal(true);
  const error = signal<UiError | null>(null);
  const attempt = signal(0);
  const asked = computed(question);
  const request = computed(() => ({ question: asked(), attempt: attempt() }));
  let last: { question: Q } | undefined;

  toObservable(request).pipe(
    switchMap((now) => {
      if (last && last.question !== now.question) value.set(undefined);
      last = now;
      loading.set(true);
      return ask(now.question).pipe(
        map((answer) => ({ answer, failure: null })),
        catchError((err: unknown) => of({ answer: undefined, failure: toUiError(err) })),
      );
    }),
    takeUntilDestroyed(inject(DestroyRef)),
  ).subscribe(({ answer, failure }) => {
    loading.set(false);
    error.set(failure);
    if (!failure) value.set(answer as T);
  });

  return {
    value: value.asReadonly(),
    loading: loading.asReadonly(),
    error: error.asReadonly(),
    reload: () => attempt.update((n) => n + 1),
    set: (v) => value.set(v),
  };
}
