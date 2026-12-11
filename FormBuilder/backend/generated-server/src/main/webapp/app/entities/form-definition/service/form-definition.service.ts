import { HttpClient, HttpResponse, httpResource } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';

import dayjs from 'dayjs/esm';
import { Observable, map } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { createRequestOption } from 'app/core/request';
import { IFormDefinition, NewFormDefinition } from '../form-definition.model';

export type PartialUpdateFormDefinition = Partial<IFormDefinition> & Pick<IFormDefinition, 'id'>;

type RestOf<T extends IFormDefinition | NewFormDefinition> = Omit<T, 'publishedAt' | 'createdAt' | 'updatedAt'> & {
  publishedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
};

export type RestFormDefinition = RestOf<IFormDefinition>;

export type NewRestFormDefinition = RestOf<NewFormDefinition>;

export type PartialUpdateRestFormDefinition = RestOf<PartialUpdateFormDefinition>;

@Service()
export class FormDefinitionsService {
  readonly formDefinitionsParams = signal<Record<string, string | number | boolean | readonly (string | number | boolean)[]> | undefined>(
    undefined,
  );
  readonly formDefinitionsResource = httpResource<RestFormDefinition[]>(() => {
    const params = this.formDefinitionsParams();
    if (!params) {
      return undefined;
    }
    return { url: this.resourceUrl, params };
  });
  /**
   * This signal holds the list of formDefinition that have been fetched. It is updated when the formDefinitionsResource emits a new value.
   * In case of error while fetching the formDefinitions, the signal is set to an empty array.
   */
  readonly formDefinitions = computed(() =>
    (this.formDefinitionsResource.hasValue() ? this.formDefinitionsResource.value() : []).map(item => this.convertValueFromServer(item)),
  );
  protected readonly resourceUrl = `${serverApiUrl}api/form-definitions`;

  protected convertValueFromServer(restFormDefinition: RestFormDefinition): IFormDefinition {
    return {
      ...restFormDefinition,
      publishedAt: restFormDefinition.publishedAt ? dayjs(restFormDefinition.publishedAt) : undefined,
      createdAt: restFormDefinition.createdAt ? dayjs(restFormDefinition.createdAt) : undefined,
      updatedAt: restFormDefinition.updatedAt ? dayjs(restFormDefinition.updatedAt) : undefined,
    };
  }
}

@Service()
export class FormDefinitionService extends FormDefinitionsService {
  protected readonly http = inject(HttpClient);

  create(formDefinition: NewFormDefinition): Observable<IFormDefinition> {
    const copy = this.convertValueFromClient(formDefinition);
    return this.http.post<RestFormDefinition>(this.resourceUrl, copy).pipe(map(res => this.convertResponseFromServer(res)));
  }

  update(formDefinition: IFormDefinition): Observable<IFormDefinition> {
    const copy = this.convertValueFromClient(formDefinition);
    return this.http
      .put<RestFormDefinition>(`${this.resourceUrl}/${encodeURIComponent(this.getFormDefinitionIdentifier(formDefinition))}`, copy)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  partialUpdate(formDefinition: PartialUpdateFormDefinition): Observable<IFormDefinition> {
    const copy = this.convertValueFromClient(formDefinition);
    return this.http
      .patch<RestFormDefinition>(`${this.resourceUrl}/${encodeURIComponent(this.getFormDefinitionIdentifier(formDefinition))}`, copy)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  find(id: number): Observable<IFormDefinition> {
    return this.http
      .get<RestFormDefinition>(`${this.resourceUrl}/${encodeURIComponent(id)}`)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  query(req?: any): Observable<HttpResponse<IFormDefinition[]>> {
    const options = createRequestOption(req);
    return this.http
      .get<RestFormDefinition[]>(this.resourceUrl, { params: options, observe: 'response' })
      .pipe(map(res => res.clone({ body: this.convertResponseArrayFromServer(res.body!) })));
  }

  delete(id: number): Observable<undefined> {
    return this.http.delete<undefined>(`${this.resourceUrl}/${encodeURIComponent(id)}`);
  }

  getFormDefinitionIdentifier(formDefinition: Pick<IFormDefinition, 'id'>): number {
    return formDefinition.id;
  }

  compareFormDefinition(o1: Pick<IFormDefinition, 'id'> | null, o2: Pick<IFormDefinition, 'id'> | null): boolean {
    return o1 && o2 ? this.getFormDefinitionIdentifier(o1) === this.getFormDefinitionIdentifier(o2) : o1 === o2;
  }

  addFormDefinitionToCollectionIfMissing<Type extends Pick<IFormDefinition, 'id'>>(
    formDefinitionCollection: Type[],
    ...formDefinitionsToCheck: (Type | null | undefined)[]
  ): Type[] {
    const formDefinitions: Type[] = formDefinitionsToCheck.filter(
      formDefinitionItem => formDefinitionItem !== null && formDefinitionItem !== undefined,
    );
    if (formDefinitions.length > 0) {
      const formDefinitionCollectionIdentifiers = formDefinitionCollection.map(formDefinitionItem =>
        this.getFormDefinitionIdentifier(formDefinitionItem),
      );
      const formDefinitionsToAdd = formDefinitions.filter(formDefinitionItem => {
        const formDefinitionIdentifier = this.getFormDefinitionIdentifier(formDefinitionItem);
        if (formDefinitionCollectionIdentifiers.includes(formDefinitionIdentifier)) {
          return false;
        }
        formDefinitionCollectionIdentifiers.push(formDefinitionIdentifier);
        return true;
      });
      return [...formDefinitionsToAdd, ...formDefinitionCollection];
    }
    return formDefinitionCollection;
  }

  protected convertValueFromClient<T extends IFormDefinition | NewFormDefinition | PartialUpdateFormDefinition>(
    formDefinition: T,
  ): RestOf<T> {
    return {
      ...formDefinition,
      publishedAt: formDefinition.publishedAt?.toJSON() ?? null,
      createdAt: formDefinition.createdAt?.toJSON() ?? null,
      updatedAt: formDefinition.updatedAt?.toJSON() ?? null,
    };
  }

  protected convertResponseFromServer(res: RestFormDefinition): IFormDefinition {
    return this.convertValueFromServer(res);
  }

  protected convertResponseArrayFromServer(res: RestFormDefinition[]): IFormDefinition[] {
    return res.map(item => this.convertValueFromServer(item));
  }
}
