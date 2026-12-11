import dayjs from 'dayjs/esm';

import { IApplication } from 'app/entities/application/application.model';

export interface IFormDefinition {
  id: number;
  name?: string | null;
  attributesJson?: string | null;
  fieldsJson?: string | null;
  publicId?: string | null;
  published?: boolean | null;
  publishedAt?: dayjs.Dayjs | null;
  createdAt?: dayjs.Dayjs | null;
  updatedAt?: dayjs.Dayjs | null;
  application?: IApplication | null;
}

export type NewFormDefinition = Omit<IFormDefinition, 'id'> & { id: null };
