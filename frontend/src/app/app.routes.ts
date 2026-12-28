import { Routes } from '@angular/router';
import { customerGuard, signedOutGuard, staffGuard } from './auth/auth-guard';
import { Login } from './login/login';
import { Shell } from './shell/shell';

export const routes: Routes = [
  { path: 'login', component: Login, canActivate: [signedOutGuard] },
  {
    path: 'register',
    canActivate: [signedOutGuard],
    loadComponent: () => import('./register/register').then((m) => m.Register),
  },
  {
    // Bank employees: officers and approvers.
    path: 'admin',
    component: Shell,
    canActivate: [staffGuard],
    data: { admin: true },
    children: [
      {
        path: '',
        loadComponent: () => import('./admin/admin-home/admin-home').then((m) => m.AdminHome),
      },
      {
        path: 'loans/:id',
        data: { admin: true },
        loadComponent: () => import('./loans/loan-details/loan-details').then((m) => m.LoanDetails),
      },
    ],
  },
  {
    // Customers. Pages are loaded on demand, so the first download stays small.
    path: '',
    component: Shell,
    canActivate: [customerGuard],
    data: { admin: false },
    children: [
      { path: '', loadComponent: () => import('./home/home').then((m) => m.Home) },
      {
        path: 'loans/new',
        loadComponent: () => import('./loans/new-loan/new-loan').then((m) => m.NewLoan),
      },
      {
        path: 'loans/:id/schedule',
        loadComponent: () =>
          import('./loans/repayment-schedule/repayment-schedule').then((m) => m.RepaymentSchedule),
      },
      {
        path: 'loans/:id',
        loadComponent: () => import('./loans/loan-details/loan-details').then((m) => m.LoanDetails),
      },
    ],
  },
  { path: '**', redirectTo: '' },
];
