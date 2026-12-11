import dayjs from 'dayjs/esm';

import { IApplication, NewApplication } from './application.model';

export const sampleWithRequiredData: IApplication = {
  id: 15800,
  name: 'hm',
};

export const sampleWithPartialData: IApplication = {
  id: 8858,
  name: 'recompense seldom',
  updatedAt: dayjs('2026-12-07T19:32'),
};

export const sampleWithFullData: IApplication = {
  id: 12884,
  name: 'hmph intrigue',
  description: '../fake-data/blob/hipster.txt',
  createdAt: dayjs('2026-12-07T20:12'),
  updatedAt: dayjs('2026-12-07T17:16'),
};

export const sampleWithNewData: NewApplication = {
  name: 'where fun',
  id: null,
};

Object.freeze(sampleWithNewData);
Object.freeze(sampleWithRequiredData);
Object.freeze(sampleWithPartialData);
Object.freeze(sampleWithFullData);
