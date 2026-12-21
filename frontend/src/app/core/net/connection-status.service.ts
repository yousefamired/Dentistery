import { Injectable, signal } from '@angular/core';

/**
 * Whether we can reach the server. The browser's online/offline events catch Wi-Fi loss;
 * the connection interceptor catches "Wi-Fi is up but the clinic server is not reachable".
 */
@Injectable({ providedIn: 'root' })
export class ConnectionStatusService {
  private readonly state = signal(navigator.onLine);
  readonly online = this.state.asReadonly();

  constructor() {
    window.addEventListener('online', () => this.state.set(true));
    window.addEventListener('offline', () => this.state.set(false));
  }

  setOnline(online: boolean): void {
    this.state.set(online);
  }
}
