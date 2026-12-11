package com.formbuilder.domain;

import java.util.Random;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;

public class FormDefinitionTestSamples {

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    public static FormDefinition getFormDefinitionSample1() {
        return new FormDefinition().id(1L).name("name1").publicId("publicId1");
    }

    public static FormDefinition getFormDefinitionSample2() {
        return new FormDefinition().id(2L).name("name2").publicId("publicId2");
    }

    public static FormDefinition getFormDefinitionRandomSampleGenerator() {
        return new FormDefinition()
            .id(longCount.incrementAndGet())
            .name(UUID.randomUUID().toString())
            .publicId(UUID.randomUUID().toString());
    }
}
