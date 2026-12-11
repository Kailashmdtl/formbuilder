import { Routes } from '@angular/router';

import { ASC } from 'app/config';
import { userRouteAccessService } from 'app/core/auth';

import ApplicationResolve from './route/application-routing-resolve.service';

const applicationRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./list/application').then(m => m.Application),
    data: {
      defaultSort: `id,${ASC}`,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/view',
    loadComponent: () => import('./detail/application-detail').then(m => m.ApplicationDetail),
    resolve: {
      application: ApplicationResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: 'new',
    loadComponent: () => import('./update/application-update').then(m => m.ApplicationUpdate),
    resolve: {
      application: ApplicationResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/edit',
    loadComponent: () => import('./update/application-update').then(m => m.ApplicationUpdate),
    resolve: {
      application: ApplicationResolve,
    },
    canActivate: [userRouteAccessService],
  },
];

export default applicationRoute;
