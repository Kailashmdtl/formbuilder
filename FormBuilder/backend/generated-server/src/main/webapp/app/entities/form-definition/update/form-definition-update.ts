import { HttpResponse } from '@angular/common/http';
import { Component, OnInit, inject, signal } from '@angular/core';
import { ReactiveFormsModule } from '@angular/forms';
import { ActivatedRoute } from '@angular/router';

import { FontAwesomeModule } from '@fortawesome/angular-fontawesome';
import { Observable, finalize, map } from 'rxjs';

import { DataUtils, EventManager, EventWithContent, FileLoadError } from 'app/core/util';
import { IApplication } from 'app/entities/application/application.model';
import { ApplicationService } from 'app/entities/application/service/application.service';
import { AlertError, AlertErrorModel } from 'app/shared/alert';
import { type BlobType } from 'app/shared/jhipster/data-utils';
import { TranslateDirective } from 'app/shared/language';
import { IFormDefinition } from '../form-definition.model';
import { FormDefinitionService } from '../service/form-definition.service';

import { FormDefinitionFormGroup, FormDefinitionFormService } from './form-definition-form.service';

@Component({
  selector: 'jhi-form-definition-update',
  templateUrl: './form-definition-update.html',
  imports: [TranslateDirective, FontAwesomeModule, AlertError, ReactiveFormsModule],
})
export class FormDefinitionUpdate implements OnInit {
  readonly isSaving = signal(false);
  formDefinition: IFormDefinition | null = null;

  applicationsSharedCollection = signal<IApplication[]>([]);

  protected dataUtils = inject(DataUtils);
  protected eventManager = inject(EventManager);
  protected formDefinitionService = inject(FormDefinitionService);
  protected formDefinitionFormService = inject(FormDefinitionFormService);
  protected applicationService = inject(ApplicationService);
  protected activatedRoute = inject(ActivatedRoute);

  // eslint-disable-next-line @typescript-eslint/member-ordering
  editForm: FormDefinitionFormGroup = this.formDefinitionFormService.createFormDefinitionFormGroup();

  compareApplication = (o1: IApplication | null, o2: IApplication | null): boolean => this.applicationService.compareApplication(o1, o2);

  ngOnInit(): void {
    this.activatedRoute.data.subscribe(({ formDefinition }) => {
      this.formDefinition = formDefinition;
      if (formDefinition) {
        this.updateForm(formDefinition);
      }

      this.loadRelationshipsOptions();
    });
  }

  byteSize(base64String: string): string {
    return this.dataUtils.byteSize(base64String);
  }

  openFile(base64String: string, contentType: string | null | undefined, blobType?: BlobType): void {
    this.dataUtils.openFile(base64String, contentType, blobType);
  }

  setFileData(event: Event, field: string, isImage: boolean): void {
    this.dataUtils.loadFileToForm(event, this.editForm, field, isImage).subscribe({
      error: (err: FileLoadError) =>
        this.eventManager.broadcast(
          new EventWithContent<AlertErrorModel>('formBuilderApp.error', { ...err, key: `error.file.${err.key}` }),
        ),
    });
  }

  previousState(): void {
    globalThis.history.back();
  }

  save(): void {
    this.isSaving.set(true);
    const formDefinition = this.formDefinitionFormService.getFormDefinition(this.editForm);
    if (formDefinition.id === null) {
      this.subscribeToSaveResponse(this.formDefinitionService.create(formDefinition));
    } else {
      this.subscribeToSaveResponse(this.formDefinitionService.update(formDefinition));
    }
  }

  protected subscribeToSaveResponse(result: Observable<IFormDefinition | null>): void {
    result.pipe(finalize(() => this.onSaveFinalize())).subscribe({
      next: () => this.onSaveSuccess(),
      error: () => this.onSaveError(),
    });
  }

  protected onSaveSuccess(): void {
    this.previousState();
  }

  protected onSaveError(): void {
    // Api for inheritance.
  }

  protected onSaveFinalize(): void {
    this.isSaving.set(false);
  }

  protected updateForm(formDefinition: IFormDefinition): void {
    this.formDefinition = formDefinition;
    this.formDefinitionFormService.resetForm(this.editForm, formDefinition);

    this.applicationsSharedCollection.update(applications =>
      this.applicationService.addApplicationToCollectionIfMissing<IApplication>(applications, formDefinition.application),
    );
  }

  protected loadRelationshipsOptions(): void {
    this.applicationService
      .query()
      .pipe(map((res: HttpResponse<IApplication[]>) => res.body ?? []))
      .pipe(
        map((applications: IApplication[]) =>
          this.applicationService.addApplicationToCollectionIfMissing<IApplication>(applications, this.formDefinition?.application),
        ),
      )
      .subscribe((applications: IApplication[]) => this.applicationsSharedCollection.set(applications));
  }
}
