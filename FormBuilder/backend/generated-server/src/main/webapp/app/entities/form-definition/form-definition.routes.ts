import { Routes } from '@angular/router';

import { ASC } from 'app/config';
import { userRouteAccessService } from 'app/core/auth';

import FormDefinitionResolve from './route/form-definition-routing-resolve.service';

const formDefinitionRoute: Routes = [
  {
    path: '',
    loadComponent: () => import('./list/form-definition').then(m => m.FormDefinition),
    data: {
      defaultSort: `id,${ASC}`,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/view',
    loadComponent: () => import('./detail/form-definition-detail').then(m => m.FormDefinitionDetail),
    resolve: {
      formDefinition: FormDefinitionResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: 'new',
    loadComponent: () => import('./update/form-definition-update').then(m => m.FormDefinitionUpdate),
    resolve: {
      formDefinition: FormDefinitionResolve,
    },
    canActivate: [userRouteAccessService],
  },
  {
    path: ':id/edit',
    loadComponent: () => import('./update/form-definition-update').then(m => m.FormDefinitionUpdate),
    resolve: {
      formDefinition: FormDefinitionResolve,
    },
    canActivate: [userRouteAccessService],
  },
];

export default formDefinitionRoute;
