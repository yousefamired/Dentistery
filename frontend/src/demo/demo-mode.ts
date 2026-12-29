import { HttpErrorResponse, HttpInterceptorFn, HttpResponse } from '@angular/common/http';
import { delay, from, mergeMap, of, throwError, timer } from 'rxjs';
import { toDate } from '../app/core/util/dates';
import { Db } from './db';
import { DemoServer, Refused } from './server';

/** Replaces src/app/core/demo-mode.ts when the app runs with `npm run demo`. Nothing leaves the browser. */
const KEY = 'demo-clinic-2';
let server: DemoServer | undefined;

/** The sample clinic lives as long as the browser tab, so a page refresh keeps your changes. */
function demoServer(): DemoServer {
  if (!server) {
    const saved = JSON.parse(sessionStorage.getItem(KEY) ?? 'null') as Db | null;
    server = new DemoServer(undefined, saved?.day === toDate(new Date()) ? saved : undefined);
  }
  return server;
}

/** Answers one request from the sample server instead of the network. */
export function answerFrom(target: () => DemoServer, waitMs: number, changed: () => void = () => undefined): HttpInterceptorFn {
  return (req, next) => {
    if (!req.url.startsWith('/api/')) return next(req);
    return from(readBody(req.body)).pipe(
      mergeMap((body) => {
        try {
          const params = new URLSearchParams(req.params.toString());
          const answer = target().handle(req.method, req.url, params, body);
          changed();
          if (req.responseType === 'blob') return from(fetch(answer as string).then((r) => r.blob()));
          return of(answer === undefined ? null : structuredClone(answer));
        } catch (err) {
          if (!(err instanceof Refused)) throw err;
          const { status, code } = err;
          return timer(waitMs).pipe(mergeMap(() =>
            throwError(() => new HttpErrorResponse({ status, url: req.url, error: { status, code } }))));
        }
      }),
      mergeMap((body) => {
        const answer = of(new HttpResponse({ status: 200, body, url: req.url }));
        return waitMs ? answer.pipe(delay(waitMs)) : answer;
      }),
    );
  };
}

/** A picture is sent as a file. The sample server keeps it as text. */
async function readBody(body: unknown): Promise<unknown> {
  const file = body instanceof FormData ? body.get('file') : null;
  if (!(file instanceof Blob)) return structuredClone(body);
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result);
    reader.onerror = () => reject(reader.error);
    reader.readAsDataURL(file);
  });
}

export const demoInterceptors: HttpInterceptorFn[] = [
  answerFrom(demoServer, 150, () => {
    try {
      sessionStorage.setItem(KEY, JSON.stringify(demoServer().db));
    } catch {
      // Full storage only means that a refresh starts over.
    }
  }),
];

export const DEMO_PEOPLE = [
  { username: 'sara', fullName: 'سارة محمود', about: 'demo.sara', password: 'demo1234' },
  { username: 'ahmed', fullName: 'د. أحمد فؤاد', about: 'demo.ahmed', password: 'demo1234' },
  { username: 'mona', fullName: 'د. منى صبري', about: 'demo.mona', password: 'demo1234' },
  { username: 'youssef', fullName: 'د. يوسف نبيل', about: 'demo.youssef', password: 'demo1234' },
  { username: 'karim', fullName: 'كريم عادل', about: 'demo.karim', password: 'demo1234' },
];
