import { HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { ActivatedRouteSnapshot, Router } from '@angular/router';

import { EMPTY, Observable, catchError, of } from 'rxjs';

import { IFormDefinition } from '../form-definition.model';
import { FormDefinitionService } from '../service/form-definition.service';

const formDefinitionResolve = (route: ActivatedRouteSnapshot): Observable<null | IFormDefinition> => {
  const { id } = route.params;
  if (id) {
    const router = inject(Router);
    const service = inject(FormDefinitionService);
    return service.find(id).pipe(
      catchError((error: HttpErrorResponse) => {
        if (error.status === 404) {
          router.navigate(['404']);
        } else {
          router.navigate(['error']);
        }
        return EMPTY;
      }),
    );
  }

  return of(null);
};

export default formDefinitionResolve;
