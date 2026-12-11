import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { sampleWithNewData, sampleWithRequiredData } from '../application.test-samples';

import { ApplicationFormService } from './application-form.service';

describe('Application Form Service', () => {
  let service: ApplicationFormService;

  beforeEach(() => {
    service = TestBed.inject(ApplicationFormService);
  });

  describe('Service methods', () => {
    describe('createApplicationFormGroup', () => {
      it('should create a new form with FormControl', () => {
        const formGroup = service.createApplicationFormGroup();

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            name: expect.any(Object),
            description: expect.any(Object),
            createdAt: expect.any(Object),
            updatedAt: expect.any(Object),
            owner: expect.any(Object),
          }),
        );
      });

      it('passing IApplication should create a new form with FormGroup', () => {
        const formGroup = service.createApplicationFormGroup(sampleWithRequiredData);

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            name: expect.any(Object),
            description: expect.any(Object),
            createdAt: expect.any(Object),
            updatedAt: expect.any(Object),
            owner: expect.any(Object),
          }),
        );
      });
    });

    describe('getApplication', () => {
      it('should return NewApplication for default Application initial value', () => {
        const formGroup = service.createApplicationFormGroup(sampleWithNewData);

        const application = service.getApplication(formGroup);

        expect(application).toMatchObject(sampleWithNewData);
      });

      it('should return NewApplication for empty Application initial value', () => {
        const formGroup = service.createApplicationFormGroup();

        const application = service.getApplication(formGroup);

        expect(application).toMatchObject({});
      });

      it('should return IApplication', () => {
        const formGroup = service.createApplicationFormGroup(sampleWithRequiredData);

        const application = service.getApplication(formGroup);

        expect(application).toMatchObject(sampleWithRequiredData);
      });
    });

    describe('resetForm', () => {
      it('passing IApplication should not enable id FormControl', () => {
        const formGroup = service.createApplicationFormGroup();
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, sampleWithRequiredData);

        expect(formGroup.controls.id.disabled).toBe(true);
      });

      it('passing NewApplication should disable id FormControl', () => {
        const formGroup = service.createApplicationFormGroup(sampleWithRequiredData);
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, { id: null });

        expect(formGroup.controls.id.disabled).toBe(true);
      });
    });
  });
});
