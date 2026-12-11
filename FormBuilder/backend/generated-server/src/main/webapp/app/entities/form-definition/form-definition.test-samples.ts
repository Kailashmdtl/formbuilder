import dayjs from 'dayjs/esm';

import { IFormDefinition, NewFormDefinition } from './form-definition.model';

export const sampleWithRequiredData: IFormDefinition = {
  id: 2084,
  name: 'onto instead extension',
  published: false,
};

export const sampleWithPartialData: IFormDefinition = {
  id: 16813,
  name: 'seemingly yahoo',
  attributesJson: '../fake-data/blob/hipster.txt',
  publicId: 'gracious',
  published: false,
  updatedAt: dayjs('2026-12-07T14:07'),
};

export const sampleWithFullData: IFormDefinition = {
  id: 19812,
  name: 'supplier miserably rejoin',
  attributesJson: '../fake-data/blob/hipster.txt',
  fieldsJson: '../fake-data/blob/hipster.txt',
  publicId: 'council',
  published: true,
  publishedAt: dayjs('2026-12-07T13:23'),
  createdAt: dayjs('2026-12-08T02:24'),
  updatedAt: dayjs('2026-12-07T17:10'),
};

export const sampleWithNewData: NewFormDefinition = {
  name: 'pfft total',
  published: true,
  id: null,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
