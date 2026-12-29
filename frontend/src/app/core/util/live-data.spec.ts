import { HttpErrorResponse } from '@angular/common/http';
import { signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Subject } from 'rxjs';
import { liveData } from './live-data';

describe('liveData', () => {
  function setup() {
    const day = signal('monday');
    const asked: { day: string; answer: Subject<string> }[] = [];
    const data = TestBed.runInInjectionContext(() => liveData(day, (d) => {
      const answer = new Subject<string>();
      asked.push({ day: d, answer });
      return answer;
    }));
    TestBed.tick();
    return { day, asked, data };
  }

  it('a slow answer for Monday never appears under Tuesday', () => {
    const { day, asked, data } = setup();
    day.set('tuesday');
    TestBed.tick();
    asked[0].answer.next('monday visits');
    expect(data.value()).toBeUndefined();
    asked[1].answer.next('tuesday visits');
    expect(data.value()).toBe('tuesday visits');
    expect(data.loading()).toBe(false);
  });

  it('reload keeps the old answer on the screen, and also after a failure', () => {
    const { asked, data } = setup();
    asked[0].answer.next('old');
    data.reload();
    TestBed.tick();
    expect(data.value()).toBe('old');
    expect(data.loading()).toBe(true);
    asked[1].answer.error(new HttpErrorResponse({ status: 0 }));
    expect(data.value()).toBe('old');
    expect(data.error()).toEqual({ key: 'common.offline' });
  });

  it('works again after a failure', () => {
    const { asked, data } = setup();
    asked[0].answer.error(new HttpErrorResponse({ status: 500 }));
    data.reload();
    TestBed.tick();
    asked[1].answer.next('fine');
    expect(data.value()).toBe('fine');
    expect(data.error()).toBeNull();
  });
});
