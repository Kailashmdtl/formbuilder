import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';

import { IFormDefinition } from '../form-definition.model';
import { sampleWithFullData, sampleWithNewData, sampleWithPartialData, sampleWithRequiredData } from '../form-definition.test-samples';

import { FormDefinitionService, RestFormDefinition } from './form-definition.service';

const requireRestSample: RestFormDefinition = {
  ...sampleWithRequiredData,
  publishedAt: sampleWithRequiredData.publishedAt?.toJSON(),
  createdAt: sampleWithRequiredData.createdAt?.toJSON(),
  updatedAt: sampleWithRequiredData.updatedAt?.toJSON(),
};

describe('FormDefinition Service', () => {
  let service: FormDefinitionService;
  let httpMock: HttpTestingController;
  let expectedResult: IFormDefinition | IFormDefinition[] | boolean | null;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClientTesting()],
    });
    expectedResult = null;
    service = TestBed.inject(FormDefinitionService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  describe('Service methods', () => {
    it('should find an element', () => {
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.find(123).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'GET' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should create a FormDefinition', () => {
      const formDefinition = { ...sampleWithNewData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.create(formDefinition).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'POST' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should update a FormDefinition', () => {
      const formDefinition = { ...sampleWithRequiredData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.update(formDefinition).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PUT' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should partial update a FormDefinition', () => {
      const patchObject = { ...sampleWithPartialData };
      const returnedFromService = { ...requireRestSample };
      const expected = { ...sampleWithRequiredData };

      service.partialUpdate(patchObject).subscribe(resp => (expectedResult = resp));

      const req = httpMock.expectOne({ method: 'PATCH' });
      req.flush(returnedFromService);
      expect(expectedResult).toMatchObject(expected);
    });

    it('should return a list of FormDefinition', () => {
      const returnedFromService = { ...requireRestSample };

      const expected = { ...sampleWithRequiredData };

      service.query().subscribe(resp => (expectedResult = resp.body));

      const req = httpMock.expectOne({ method: 'GET' });
      req.flush([returnedFromService]);
      expect(expectedResult).toMatchObject([expected]);
    });

    it('should delete a FormDefinition', () => {
      service.delete(123).subscribe();

      const requests = httpMock.match({ method: 'DELETE' });
      expect(requests).toHaveLength(1);
    });

    describe('addFormDefinitionToCollectionIfMissing', () => {
      it('should add a FormDefinition to an empty array', () => {
        const formDefinition: IFormDefinition = sampleWithRequiredData;
        expectedResult = service.addFormDefinitionToCollectionIfMissing([], formDefinition);
        expect(expectedResult).toEqual([formDefinition]);
      });

      it('should not add a FormDefinition to an array that contains it', () => {
        const formDefinition: IFormDefinition = sampleWithRequiredData;
        const formDefinitionCollection: IFormDefinition[] = [
          {
            ...formDefinition,
          },
          sampleWithPartialData,
        ];
        expectedResult = service.addFormDefinitionToCollectionIfMissing(formDefinitionCollection, formDefinition);
        expect(expectedResult).toHaveLength(2);
      });

      it("should add a FormDefinition to an array that doesn't contain it", () => {
        const formDefinition: IFormDefinition = sampleWithRequiredData;
        const formDefinitionCollection: IFormDefinition[] = [sampleWithPartialData];
        expectedResult = service.addFormDefinitionToCollectionIfMissing(formDefinitionCollection, formDefinition);
        expect(expectedResult).toHaveLength(2);
        expect(expectedResult).toContain(formDefinition);
      });

      it('should add only unique FormDefinition to an array', () => {
        const formDefinitionArray: IFormDefinition[] = [sampleWithRequiredData, sampleWithPartialData, sampleWithFullData];
        const formDefinitionCollection: IFormDefinition[] = [sampleWithRequiredData];
        expectedResult = service.addFormDefinitionToCollectionIfMissing(formDefinitionCollection, ...formDefinitionArray);
        expect(expectedResult).toHaveLength(3);
      });

      it('should accept varargs', () => {
        const formDefinition: IFormDefinition = sampleWithRequiredData;
        const formDefinition2: IFormDefinition = sampleWithPartialData;
        expectedResult = service.addFormDefinitionToCollectionIfMissing([], formDefinition, formDefinition2);
        expect(expectedResult).toEqual([formDefinition, formDefinition2]);
      });

      it('should accept null and undefined values', () => {
        const formDefinition: IFormDefinition = sampleWithRequiredData;
        expectedResult = service.addFormDefinitionToCollectionIfMissing([], null, formDefinition, undefined);
        expect(expectedResult).toEqual([formDefinition]);
      });

      it('should return initial array if no FormDefinition is added', () => {
        const formDefinitionCollection: IFormDefinition[] = [sampleWithRequiredData];
        expectedResult = service.addFormDefinitionToCollectionIfMissing(formDefinitionCollection, undefined, null);
        expect(expectedResult).toEqual(formDefinitionCollection);
      });
    });

    describe('compareFormDefinition', () => {
      it('should return true if both entities are null', () => {
        const entity1 = null;
        const entity2 = null;

        const compareResult = service.compareFormDefinition(entity1, entity2);

        expect(compareResult).toEqual(true);
      });

      it('should return false if one entity is null', () => {
        const entity1 = { id: 3311 };
        const entity2 = null;

        const compareResult1 = service.compareFormDefinition(entity1, entity2);
        const compareResult2 = service.compareFormDefinition(entity2, entity1);

        expect(compareResult1).toEqual(false);
        expect(compareResult2).toEqual(false);
      });

      it('should return false if primaryKey differs', () => {
        const entity1 = { id: 3311 };
        const entity2 = { id: 32140 };

        const compareResult1 = service.compareFormDefinition(entity1, entity2);
        const compareResult2 = service.compareFormDefinition(entity2, entity1);

        expect(compareResult1).toEqual(false);
        expect(compareResult2).toEqual(false);
      });

      it('should return true if primaryKey matches', () => {
        const entity1 = { id: 3311 };
        const entity2 = { id: 3311 };

        const compareResult1 = service.compareFormDefinition(entity1, entity2);
        const compareResult2 = service.compareFormDefinition(entity2, entity1);

        expect(compareResult1).toEqual(true);
        expect(compareResult2).toEqual(true);
      });
    });
  });

  afterEach(() => {
    httpMock.verify();
  });
});
