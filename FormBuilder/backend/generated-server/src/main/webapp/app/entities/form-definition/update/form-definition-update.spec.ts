import { beforeEach, describe, expect, it, vi } from 'vitest';
import { HttpResponse } from '@angular/common/http';
import { provideHttpClientTesting } from '@angular/common/http/testing';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { ActivatedRoute } from '@angular/router';

import { provideTranslateService } from '@ngx-translate/core';
import { Subject, from, of } from 'rxjs';

import { IApplication } from 'app/entities/application/application.model';
import { ApplicationService } from 'app/entities/application/service/application.service';
import { IFormDefinition } from '../form-definition.model';
import { FormDefinitionService } from '../service/form-definition.service';

import { FormDefinitionFormService } from './form-definition-form.service';
import { FormDefinitionUpdate } from './form-definition-update';

describe('FormDefinition Management Update Component', () => {
  let comp: FormDefinitionUpdate;
  let fixture: ComponentFixture<FormDefinitionUpdate>;
  let activatedRoute: ActivatedRoute;
  let formDefinitionFormService: FormDefinitionFormService;
  let formDefinitionService: FormDefinitionService;
  let applicationService: ApplicationService;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [
        provideTranslateService(),
        provideHttpClientTesting(),
        {
          provide: ActivatedRoute,
          useValue: {
            params: from([{}]),
          },
        },
      ],
    });

    fixture = TestBed.createComponent(FormDefinitionUpdate);
    activatedRoute = TestBed.inject(ActivatedRoute);
    formDefinitionFormService = TestBed.inject(FormDefinitionFormService);
    formDefinitionService = TestBed.inject(FormDefinitionService);
    applicationService = TestBed.inject(ApplicationService);

    comp = fixture.componentInstance;
  });

  describe('ngOnInit', () => {
    it('should call Application query and add missing value', () => {
      const formDefinition: IFormDefinition = { id: 32140 };
      const application: IApplication = { id: 8867 };
      formDefinition.application = application;

      const applicationCollection: IApplication[] = [{ id: 8867 }];
      vi.spyOn(applicationService, 'query').mockReturnValue(of(new HttpResponse({ body: applicationCollection })));
      const additionalApplications = [application];
      const expectedCollection: IApplication[] = [...additionalApplications, ...applicationCollection];
      vi.spyOn(applicationService, 'addApplicationToCollectionIfMissing').mockReturnValue(expectedCollection);

      activatedRoute.data = of({ formDefinition });
      comp.ngOnInit();

      expect(applicationService.query).toHaveBeenCalled();
      expect(applicationService.addApplicationToCollectionIfMissing).toHaveBeenCalledWith(
        applicationCollection,
        ...additionalApplications.map(i => expect.objectContaining(i) as typeof i),
      );
      expect(comp.applicationsSharedCollection()).toEqual(expectedCollection);
    });

    it('should update editForm', () => {
      const formDefinition: IFormDefinition = { id: 32140 };
      const application: IApplication = { id: 8867 };
      formDefinition.application = application;

      activatedRoute.data = of({ formDefinition });
      comp.ngOnInit();

      expect(comp.applicationsSharedCollection()).toContainEqual(application);
      expect(comp.formDefinition).toEqual(formDefinition);
    });
  });

  describe('save', () => {
    it('should call update service on save for existing entity', () => {
      // GIVEN
      const saveSubject = new Subject<IFormDefinition>();
      const formDefinition = { id: 3311 };
      vi.spyOn(formDefinitionFormService, 'getFormDefinition').mockReturnValue(formDefinition);
      vi.spyOn(formDefinitionService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ formDefinition });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(formDefinition);
      saveSubject.complete();

      // THEN
      expect(formDefinitionFormService.getFormDefinition).toHaveBeenCalled();
      expect(comp.previousState).toHaveBeenCalled();
      expect(formDefinitionService.update).toHaveBeenCalledWith(expect.objectContaining(formDefinition));
      expect(comp.isSaving()).toEqual(false);
    });

    it('should call create service on save for new entity', () => {
      // GIVEN
      const saveSubject = new Subject<IFormDefinition>();
      const formDefinition = { id: 3311 };
      vi.spyOn(formDefinitionFormService, 'getFormDefinition').mockReturnValue({ id: null });
      vi.spyOn(formDefinitionService, 'create').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ formDefinition: null });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.next(formDefinition);
      saveSubject.complete();

      // THEN
      expect(formDefinitionFormService.getFormDefinition).toHaveBeenCalled();
      expect(formDefinitionService.create).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).toHaveBeenCalled();
    });

    it('should set isSaving to false on error', () => {
      // GIVEN
      const saveSubject = new Subject<IFormDefinition>();
      const formDefinition = { id: 3311 };
      vi.spyOn(formDefinitionService, 'update').mockReturnValue(saveSubject);
      vi.spyOn(comp, 'previousState');
      activatedRoute.data = of({ formDefinition });
      comp.ngOnInit();

      // WHEN
      comp.save();
      expect(comp.isSaving()).toEqual(true);
      saveSubject.error('This is an error!');

      // THEN
      expect(formDefinitionService.update).toHaveBeenCalled();
      expect(comp.isSaving()).toEqual(false);
      expect(comp.previousState).not.toHaveBeenCalled();
    });
  });

  describe('Compare relationships', () => {
    describe('compareApplication', () => {
      it('should forward to applicationService', () => {
        const entity = { id: 8867 };
        const entity2 = { id: 27535 };
        vi.spyOn(applicationService, 'compareApplication');
        comp.compareApplication(entity, entity2);
        expect(applicationService.compareApplication).toHaveBeenCalledWith(entity, entity2);
      });
    });
  });
});
