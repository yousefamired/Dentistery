import { Routes } from '@angular/router';
import { authGuard } from './core/auth/auth.guards';
import { HomePage } from './features/home/home.page';
import { ShellComponent } from './layout/shell.component';

export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./features/login/login.page').then((m) => m.LoginPage) },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [{ path: '', component: HomePage }],
  },
  { path: '**', redirectTo: '' },
];
