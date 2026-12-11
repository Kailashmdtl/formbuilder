import { Service } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';

import dayjs from 'dayjs/esm';

import { DATE_TIME_FORMAT } from 'app/config';
import { IFormDefinition, NewFormDefinition } from '../form-definition.model';

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { id: unknown }> = Partial<Omit<T, 'id'>> & { id: T['id'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IFormDefinition for edit and NewFormDefinitionFormGroupInput for create.
 */
type FormDefinitionFormGroupInput = IFormDefinition | PartialWithRequiredKeyOf<NewFormDefinition>;

/**
 * Type that converts some properties for forms.
 */
type FormValueOf<T extends IFormDefinition | NewFormDefinition> = Omit<T, 'publishedAt' | 'createdAt' | 'updatedAt'> & {
  publishedAt?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
};

type FormDefinitionFormRawValue = FormValueOf<IFormDefinition>;

type NewFormDefinitionFormRawValue = FormValueOf<NewFormDefinition>;

type FormDefinitionFormDefaults = Pick<NewFormDefinition, 'id' | 'published' | 'publishedAt' | 'createdAt' | 'updatedAt'>;

type FormDefinitionFormGroupContent = {
  id: FormControl<FormDefinitionFormRawValue['id'] | NewFormDefinition['id']>;
  name: FormControl<FormDefinitionFormRawValue['name']>;
  attributesJson: FormControl<FormDefinitionFormRawValue['attributesJson']>;
  fieldsJson: FormControl<FormDefinitionFormRawValue['fieldsJson']>;
  publicId: FormControl<FormDefinitionFormRawValue['publicId']>;
  published: FormControl<FormDefinitionFormRawValue['published']>;
  publishedAt: FormControl<FormDefinitionFormRawValue['publishedAt']>;
  createdAt: FormControl<FormDefinitionFormRawValue['createdAt']>;
  updatedAt: FormControl<FormDefinitionFormRawValue['updatedAt']>;
  application: FormControl<FormDefinitionFormRawValue['application']>;
};

export type FormDefinitionFormGroup = FormGroup<FormDefinitionFormGroupContent>;

@Service()
export class FormDefinitionFormService {
  createFormDefinitionFormGroup(formDefinition?: FormDefinitionFormGroupInput): FormDefinitionFormGroup {
    const formDefinitionRawValue = this.convertFormDefinitionToFormDefinitionRawValue({
      ...this.getFormDefaults(),
      ...(formDefinition ?? { id: null }),
    });

    return new FormGroup<FormDefinitionFormGroupContent>({
      id: new FormControl(
        { value: formDefinitionRawValue.id, disabled: true },
        {
          nonNullable: true,
          validators: [Validators.required],
        },
      ),
      name: new FormControl(formDefinitionRawValue.name, {
        validators: [Validators.required, Validators.maxLength(150)],
      }),
      attributesJson: new FormControl(formDefinitionRawValue.attributesJson),
      fieldsJson: new FormControl(formDefinitionRawValue.fieldsJson),
      publicId: new FormControl(formDefinitionRawValue.publicId),
      published: new FormControl(formDefinitionRawValue.published, {
        validators: [Validators.required],
      }),
      publishedAt: new FormControl(formDefinitionRawValue.publishedAt),
      createdAt: new FormControl(formDefinitionRawValue.createdAt),
      updatedAt: new FormControl(formDefinitionRawValue.updatedAt),
      application: new FormControl(formDefinitionRawValue.application, {
        validators: [Validators.required],
      }),
    });
  }

  getFormDefinition(form: FormDefinitionFormGroup): IFormDefinition | NewFormDefinition {
    return this.convertFormDefinitionRawValueToFormDefinition(form.getRawValue());
  }

  resetForm(form: FormDefinitionFormGroup, formDefinition: FormDefinitionFormGroupInput): void {
    const formDefinitionRawValue = this.convertFormDefinitionToFormDefinitionRawValue({ ...this.getFormDefaults(), ...formDefinition });
    form.reset({
      ...formDefinitionRawValue,
      id: { value: formDefinitionRawValue.id, disabled: true },
    });
  }

  private getFormDefaults(): FormDefinitionFormDefaults {
    const currentTime = dayjs();

    return {
      id: null,
      published: false,
      publishedAt: currentTime,
      createdAt: currentTime,
      updatedAt: currentTime,
    };
  }

  private convertFormDefinitionRawValueToFormDefinition(
    rawFormDefinition: FormDefinitionFormRawValue | NewFormDefinitionFormRawValue,
  ): IFormDefinition | NewFormDefinition {
    return {
      ...rawFormDefinition,
      publishedAt: dayjs(rawFormDefinition.publishedAt, DATE_TIME_FORMAT),
      createdAt: dayjs(rawFormDefinition.createdAt, DATE_TIME_FORMAT),
      updatedAt: dayjs(rawFormDefinition.updatedAt, DATE_TIME_FORMAT),
    };
  }

  private convertFormDefinitionToFormDefinitionRawValue(
    formDefinition: IFormDefinition | (Partial<NewFormDefinition> & FormDefinitionFormDefaults),
  ): FormDefinitionFormRawValue | PartialWithRequiredKeyOf<NewFormDefinitionFormRawValue> {
    return {
      ...formDefinition,
      publishedAt: formDefinition.publishedAt ? formDefinition.publishedAt.format(DATE_TIME_FORMAT) : undefined,
      createdAt: formDefinition.createdAt ? formDefinition.createdAt.format(DATE_TIME_FORMAT) : undefined,
      updatedAt: formDefinition.updatedAt ? formDefinition.updatedAt.format(DATE_TIME_FORMAT) : undefined,
    };
  }
}
