import { beforeEach, describe, expect, it } from 'vitest';
import { TestBed } from '@angular/core/testing';

import { sampleWithNewData, sampleWithRequiredData } from '../form-definition.test-samples';

import { FormDefinitionFormService } from './form-definition-form.service';

describe('FormDefinition Form Service', () => {
  let service: FormDefinitionFormService;

  beforeEach(() => {
    service = TestBed.inject(FormDefinitionFormService);
  });

  describe('Service methods', () => {
    describe('createFormDefinitionFormGroup', () => {
      it('should create a new form with FormControl', () => {
        const formGroup = service.createFormDefinitionFormGroup();

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            name: expect.any(Object),
            attributesJson: expect.any(Object),
            fieldsJson: expect.any(Object),
            publicId: expect.any(Object),
            published: expect.any(Object),
            publishedAt: expect.any(Object),
            createdAt: expect.any(Object),
            updatedAt: expect.any(Object),
            application: expect.any(Object),
          }),
        );
      });

      it('passing IFormDefinition should create a new form with FormGroup', () => {
        const formGroup = service.createFormDefinitionFormGroup(sampleWithRequiredData);

        expect(formGroup.controls).toEqual(
          expect.objectContaining({
            id: expect.any(Object),
            name: expect.any(Object),
            attributesJson: expect.any(Object),
            fieldsJson: expect.any(Object),
            publicId: expect.any(Object),
            published: expect.any(Object),
            publishedAt: expect.any(Object),
            createdAt: expect.any(Object),
            updatedAt: expect.any(Object),
            application: expect.any(Object),
          }),
        );
      });
    });

    describe('getFormDefinition', () => {
      it('should return NewFormDefinition for default FormDefinition initial value', () => {
        const formGroup = service.createFormDefinitionFormGroup(sampleWithNewData);

        const formDefinition = service.getFormDefinition(formGroup);

        expect(formDefinition).toMatchObject(sampleWithNewData);
      });

      it('should return NewFormDefinition for empty FormDefinition initial value', () => {
        const formGroup = service.createFormDefinitionFormGroup();

        const formDefinition = service.getFormDefinition(formGroup);

        expect(formDefinition).toMatchObject({});
      });

      it('should return IFormDefinition', () => {
        const formGroup = service.createFormDefinitionFormGroup(sampleWithRequiredData);

        const formDefinition = service.getFormDefinition(formGroup);

        expect(formDefinition).toMatchObject(sampleWithRequiredData);
      });
    });

    describe('resetForm', () => {
      it('passing IFormDefinition should not enable id FormControl', () => {
        const formGroup = service.createFormDefinitionFormGroup();
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, sampleWithRequiredData);

        expect(formGroup.controls.id.disabled).toBe(true);
      });

      it('passing NewFormDefinition should disable id FormControl', () => {
        const formGroup = service.createFormDefinitionFormGroup(sampleWithRequiredData);
        expect(formGroup.controls.id.disabled).toBe(true);

        service.resetForm(formGroup, { id: null });

        expect(formGroup.controls.id.disabled).toBe(true);
      });
    });
  });
});
