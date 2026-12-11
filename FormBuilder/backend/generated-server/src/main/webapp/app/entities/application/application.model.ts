import dayjs from 'dayjs/esm';

import { IUser } from 'app/entities/user/user.model';

export interface IApplication {
  id: number;
  name?: string | null;
  description?: string | null;
  createdAt?: dayjs.Dayjs | null;
  updatedAt?: dayjs.Dayjs | null;
  owner?: Pick<IUser, 'id' | 'login'> | null;
}

export type NewApplication = Omit<IApplication, 'id'> & { id: null };
