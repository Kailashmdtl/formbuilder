import { HttpClient, HttpResponse, httpResource } from '@angular/common/http';
import { Service, computed, inject, signal } from '@angular/core';

import dayjs from 'dayjs/esm';
import { Observable, map } from 'rxjs';

import { serverApiUrl } from 'app/config';
import { createRequestOption } from 'app/core/request';
import { IApplication, NewApplication } from '../application.model';

export type PartialUpdateApplication = Partial<IApplication> & Pick<IApplication, 'id'>;

type RestOf<T extends IApplication | NewApplication> = Omit<T, 'createdAt' | 'updatedAt'> & {
  createdAt?: string | null;
  updatedAt?: string | null;
};

export type RestApplication = RestOf<IApplication>;

export type NewRestApplication = RestOf<NewApplication>;

export type PartialUpdateRestApplication = RestOf<PartialUpdateApplication>;

@Service()
export class ApplicationsService {
  readonly applicationsParams = signal<Record<string, string | number | boolean | readonly (string | number | boolean)[]> | undefined>(
    undefined,
  );
  readonly applicationsResource = httpResource<RestApplication[]>(() => {
    const params = this.applicationsParams();
    if (!params) {
      return undefined;
    }
    return { url: this.resourceUrl, params };
  });
  /**
   * This signal holds the list of application that have been fetched. It is updated when the applicationsResource emits a new value.
   * In case of error while fetching the applications, the signal is set to an empty array.
   */
  readonly applications = computed(() =>
    (this.applicationsResource.hasValue() ? this.applicationsResource.value() : []).map(item => this.convertValueFromServer(item)),
  );
  protected readonly resourceUrl = `${serverApiUrl}api/applications`;

  protected convertValueFromServer(restApplication: RestApplication): IApplication {
    return {
      ...restApplication,
      createdAt: restApplication.createdAt ? dayjs(restApplication.createdAt) : undefined,
      updatedAt: restApplication.updatedAt ? dayjs(restApplication.updatedAt) : undefined,
    };
  }
}

@Service()
export class ApplicationService extends ApplicationsService {
  protected readonly http = inject(HttpClient);

  create(application: NewApplication): Observable<IApplication> {
    const copy = this.convertValueFromClient(application);
    return this.http.post<RestApplication>(this.resourceUrl, copy).pipe(map(res => this.convertResponseFromServer(res)));
  }

  update(application: IApplication): Observable<IApplication> {
    const copy = this.convertValueFromClient(application);
    return this.http
      .put<RestApplication>(`${this.resourceUrl}/${encodeURIComponent(this.getApplicationIdentifier(application))}`, copy)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  partialUpdate(application: PartialUpdateApplication): Observable<IApplication> {
    const copy = this.convertValueFromClient(application);
    return this.http
      .patch<RestApplication>(`${this.resourceUrl}/${encodeURIComponent(this.getApplicationIdentifier(application))}`, copy)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  find(id: number): Observable<IApplication> {
    return this.http
      .get<RestApplication>(`${this.resourceUrl}/${encodeURIComponent(id)}`)
      .pipe(map(res => this.convertResponseFromServer(res)));
  }

  query(req?: any): Observable<HttpResponse<IApplication[]>> {
    const options = createRequestOption(req);
    return this.http
      .get<RestApplication[]>(this.resourceUrl, { params: options, observe: 'response' })
      .pipe(map(res => res.clone({ body: this.convertResponseArrayFromServer(res.body!) })));
  }

  delete(id: number): Observable<undefined> {
    return this.http.delete<undefined>(`${this.resourceUrl}/${encodeURIComponent(id)}`);
  }

  getApplicationIdentifier(application: Pick<IApplication, 'id'>): number {
    return application.id;
  }

  compareApplication(o1: Pick<IApplication, 'id'> | null, o2: Pick<IApplication, 'id'> | null): boolean {
    return o1 && o2 ? this.getApplicationIdentifier(o1) === this.getApplicationIdentifier(o2) : o1 === o2;
  }

  addApplicationToCollectionIfMissing<Type extends Pick<IApplication, 'id'>>(
    applicationCollection: Type[],
    ...applicationsToCheck: (Type | null | undefined)[]
  ): Type[] {
    const applications: Type[] = applicationsToCheck.filter(applicationItem => applicationItem !== null && applicationItem !== undefined);
    if (applications.length > 0) {
      const applicationCollectionIdentifiers = applicationCollection.map(applicationItem => this.getApplicationIdentifier(applicationItem));
      const applicationsToAdd = applications.filter(applicationItem => {
        const applicationIdentifier = this.getApplicationIdentifier(applicationItem);
        if (applicationCollectionIdentifiers.includes(applicationIdentifier)) {
          return false;
        }
        applicationCollectionIdentifiers.push(applicationIdentifier);
        return true;
      });
      return [...applicationsToAdd, ...applicationCollection];
    }
    return applicationCollection;
  }

  protected convertValueFromClient<T extends IApplication | NewApplication | PartialUpdateApplication>(application: T): RestOf<T> {
    return {
      ...application,
      createdAt: application.createdAt?.toJSON() ?? null,
      updatedAt: application.updatedAt?.toJSON() ?? null,
    };
  }

  protected convertResponseFromServer(res: RestApplication): IApplication {
    return this.convertValueFromServer(res);
  }

  protected convertResponseArrayFromServer(res: RestApplication[]): IApplication[] {
    return res.map(item => this.convertValueFromServer(item));
  }
}
