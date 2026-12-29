import { TestBed } from '@angular/core/testing';
import { HttpClient, provideHttpClient, withInterceptors } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { ConnectionStatusService } from './connection-status.service';
import { connectionInterceptor } from './connection.interceptor';

describe('ConnectionStatusService', () => {
  let service: ConnectionStatusService;
  let http: HttpClient;
  let httpTesting: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideHttpClient(withInterceptors([connectionInterceptor])),
        provideHttpClientTesting(),
      ],
    });
    service = TestBed.inject(ConnectionStatusService);
    http = TestBed.inject(HttpClient);
    httpTesting = TestBed.inject(HttpTestingController);
  });

  it('goes offline on window offline event and back online', () => {
    window.dispatchEvent(new Event('offline'));
    expect(service.online()).toBe(false);
    window.dispatchEvent(new Event('online'));
    expect(service.online()).toBe(true);
  });

  it('a request that never reached the server (status 0) means offline', () => {
    http.get('/api/me').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/me').error(new ProgressEvent('error'), { status: 0 });
    expect(service.online()).toBe(false);
  });

  it('any server answer, even an error, means online again', () => {
    window.dispatchEvent(new Event('offline'));
    http.get('/api/me').subscribe({ error: () => undefined });
    httpTesting.expectOne('/api/me').flush(null, { status: 401, statusText: 'Unauthorized' });
    expect(service.online()).toBe(true);
  });

  it('stays offline while a request is only sent, and goes online when the answer arrives', () => {
    service.setOnline(false);
    http.get('/api/me').subscribe();
    expect(service.online()).toBe(false);
    httpTesting.expectOne('/api/me').flush({});
    expect(service.online()).toBe(true);
  });
});
