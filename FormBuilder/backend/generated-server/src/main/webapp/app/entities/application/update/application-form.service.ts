import { Service } from '@angular/core';
import { FormControl, FormGroup, Validators } from '@angular/forms';

import dayjs from 'dayjs/esm';

import { DATE_TIME_FORMAT } from 'app/config';
import { IApplication, NewApplication } from '../application.model';

/**
 * A partial Type with required key is used as form input.
 */
type PartialWithRequiredKeyOf<T extends { id: unknown }> = Partial<Omit<T, 'id'>> & { id: T['id'] };

/**
 * Type for createFormGroup and resetForm argument.
 * It accepts IApplication for edit and NewApplicationFormGroupInput for create.
 */
type ApplicationFormGroupInput = IApplication | PartialWithRequiredKeyOf<NewApplication>;

/**
 * Type that converts some properties for forms.
 */
type FormValueOf<T extends IApplication | NewApplication> = Omit<T, 'createdAt' | 'updatedAt'> & {
  createdAt?: string | null;
  updatedAt?: string | null;
};

type ApplicationFormRawValue = FormValueOf<IApplication>;

type NewApplicationFormRawValue = FormValueOf<NewApplication>;

type ApplicationFormDefaults = Pick<NewApplication, 'id' | 'createdAt' | 'updatedAt'>;

type ApplicationFormGroupContent = {
  id: FormControl<ApplicationFormRawValue['id'] | NewApplication['id']>;
  name: FormControl<ApplicationFormRawValue['name']>;
  description: FormControl<ApplicationFormRawValue['description']>;
  createdAt: FormControl<ApplicationFormRawValue['createdAt']>;
  updatedAt: FormControl<ApplicationFormRawValue['updatedAt']>;
  owner: FormControl<ApplicationFormRawValue['owner']>;
};

export type ApplicationFormGroup = FormGroup<ApplicationFormGroupContent>;

@Service()
export class ApplicationFormService {
  createApplicationFormGroup(application?: ApplicationFormGroupInput): ApplicationFormGroup {
    const applicationRawValue = this.convertApplicationToApplicationRawValue({
      ...this.getFormDefaults(),
      ...(application ?? { id: null }),
    });

    return new FormGroup<ApplicationFormGroupContent>({
      id: new FormControl(
        { value: applicationRawValue.id, disabled: true },
        {
          nonNullable: true,
          validators: [Validators.required],
        },
      ),
      name: new FormControl(applicationRawValue.name, {
        validators: [Validators.required, Validators.maxLength(150)],
      }),
      description: new FormControl(applicationRawValue.description),
      createdAt: new FormControl(applicationRawValue.createdAt),
      updatedAt: new FormControl(applicationRawValue.updatedAt),
      owner: new FormControl(applicationRawValue.owner, {
        validators: [Validators.required],
      }),
    });
  }

  getApplication(form: ApplicationFormGroup): IApplication | NewApplication {
    return this.convertApplicationRawValueToApplication(form.getRawValue());
  }

  resetForm(form: ApplicationFormGroup, application: ApplicationFormGroupInput): void {
    const applicationRawValue = this.convertApplicationToApplicationRawValue({ ...this.getFormDefaults(), ...application });
    form.reset({
      ...applicationRawValue,
      id: { value: applicationRawValue.id, disabled: true },
    });
  }

  private getFormDefaults(): ApplicationFormDefaults {
    const currentTime = dayjs();

    return {
      id: null,
      createdAt: currentTime,
      updatedAt: currentTime,
    };
  }

  private convertApplicationRawValueToApplication(
    rawApplication: ApplicationFormRawValue | NewApplicationFormRawValue,
  ): IApplication | NewApplication {
    return {
      ...rawApplication,
      createdAt: dayjs(rawApplication.createdAt, DATE_TIME_FORMAT),
      updatedAt: dayjs(rawApplication.updatedAt, DATE_TIME_FORMAT),
    };
  }

  private convertApplicationToApplicationRawValue(
    application: IApplication | (Partial<NewApplication> & ApplicationFormDefaults),
  ): ApplicationFormRawValue | PartialWithRequiredKeyOf<NewApplicationFormRawValue> {
    return {
      ...application,
      createdAt: application.createdAt ? application.createdAt.format(DATE_TIME_FORMAT) : undefined,
      updatedAt: application.updatedAt ? application.updatedAt.format(DATE_TIME_FORMAT) : undefined,
    };
  }
}
