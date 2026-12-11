import { Routes } from '@angular/router';

const routes: Routes = [
  {
    path: 'user-management',
    title: 'userManagement.home.title',
    loadChildren: () => import('./admin/user-management/user-management.routes'),
  },
  {
    path: 'authority',
    title: 'formBuilderApp.adminAuthority.home.title',
    loadChildren: () => import('./admin/authority/authority.routes'),
  },
  {
    path: 'application',
    title: 'formBuilderApp.application.home.title',
    loadChildren: () => import('./application/application.routes'),
  },
  {
    path: 'form-definition',
    title: 'formBuilderApp.formDefinition.home.title',
    loadChildren: () => import('./form-definition/form-definition.routes'),
  },
  // jhipster-needle-add-entity-route - JHipster will add entity modules routes here
];

export default routes;
