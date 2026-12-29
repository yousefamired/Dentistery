import { Routes } from '@angular/router';
import { ACCESS } from './core/auth/access';
import { accessGuard, authGuard } from './core/auth/auth.guards';
import { ShellComponent } from './layout/shell.component';

/** Every page is loaded the first time it is opened, so the first screen stays fast. */
export const routes: Routes = [
  { path: 'login', loadComponent: () => import('./features/login/login.page').then((m) => m.LoginPage) },
  {
    path: '',
    component: ShellComponent,
    canActivate: [authGuard],
    children: [
      { path: '', loadComponent: () => import('./features/today/today.page').then((m) => m.TodayPage) },
      { path: 'appointments', loadComponent: () => import('./features/appointments/appointments.page').then((m) => m.AppointmentsPage) },
      { path: 'patients', loadComponent: () => import('./features/patients/patients.page').then((m) => m.PatientsPage) },
      { path: 'patients/:id', loadComponent: () => import('./features/patients/patient.page').then((m) => m.PatientPage) },
      { path: 'visits/:id', loadComponent: () => import('./features/visits/visit.page').then((m) => m.VisitPage) },
      { path: 'notifications', loadComponent: () => import('./features/notifications/notifications.page').then((m) => m.NotificationsPage) },
      { path: 'hours', loadComponent: () => import('./features/hours/hours.page').then((m) => m.HoursPage) },
      { path: 'services', loadComponent: () => import('./features/services/services.page').then((m) => m.ServicesPage) },
      {
        path: 'receipts',
        canActivate: [accessGuard(ACCESS.finance)],
        loadComponent: () => import('./features/receipts/receipts.page').then((m) => m.ReceiptsPage),
      },
      // One receipt is part of the patient file, so everybody may open it.
      { path: 'receipts/:id', loadComponent: () => import('./features/receipts/receipt.page').then((m) => m.ReceiptPage) },
      {
        path: 'cash',
        canActivate: [accessGuard(ACCESS.takePayments)],
        loadComponent: () => import('./features/receipts/cash.page').then((m) => m.CashPage),
      },
      {
        path: 'supplies',
        canActivate: [accessGuard(ACCESS.supplies)],
        loadComponent: () => import('./features/supplies/supplies.page').then((m) => m.SuppliesPage),
      },
      {
        path: 'activity',
        canActivate: [accessGuard(ACCESS.dentist)],
        loadComponent: () => import('./features/reports/activity.page').then((m) => m.ActivityPage),
      },
      {
        path: 'revenue',
        canActivate: [accessGuard(ACCESS.finance)],
        loadComponent: () => import('./features/reports/revenue.page').then((m) => m.RevenuePage),
      },
      {
        path: 'expenses',
        canActivate: [accessGuard(ACCESS.finance)],
        loadComponent: () => import('./features/expenses/expenses.page').then((m) => m.ExpensesPage),
      },
      {
        path: 'payroll',
        canActivate: [accessGuard(ACCESS.payroll)],
        loadComponent: () => import('./features/payroll/payroll.page').then((m) => m.PayrollPage),
      },
      {
        path: 'users',
        canActivate: [accessGuard(ACCESS.admin)],
        loadComponent: () => import('./features/users/users-list.page').then((m) => m.UsersListPage),
      },
      {
        path: 'settings',
        canActivate: [accessGuard(ACCESS.admin)],
        loadComponent: () => import('./features/settings/settings.page').then((m) => m.SettingsPage),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
