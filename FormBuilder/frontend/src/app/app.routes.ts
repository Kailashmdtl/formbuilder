import { Routes } from '@angular/router';
import { authGuard, guestGuard } from './api.service';
import { LoginPage, SignupPage } from './pages/auth.pages';
import { Shell } from './pages/shell';
import { ApplicationsPage } from './pages/applications.page';
import { AppFormsPage } from './pages/app-forms.page';
import { BuilderPage } from './pages/builder.page';
import { PreviewPage } from './pages/preview.page';
import { EmbedPage } from './pages/embed.page';
import { GeneratePage } from './pages/generate.page';
import { SubmissionsPage } from './pages/submissions.page';

export const routes: Routes = [
  { path: 'login', component: LoginPage, canActivate: [guestGuard] },
  { path: 'signup', component: SignupPage, canActivate: [guestGuard] },
  { path: 'embed/:publicId', component: EmbedPage },
  {
    path: '',
    component: Shell,
    canActivate: [authGuard],
    children: [
      { path: '', pathMatch: 'full', redirectTo: 'apps' },
      { path: 'apps', component: ApplicationsPage },
      { path: 'apps/:appId', component: AppFormsPage },
      { path: 'apps/:appId/generate', component: GeneratePage },
      { path: 'apps/:appId/forms/:formId/submissions', component: SubmissionsPage },
      { path: 'apps/:appId/forms/:formId', component: BuilderPage },
      { path: 'apps/:appId/forms/:formId/preview', component: PreviewPage },
    ],
  },
  { path: '**', redirectTo: '' },
];
