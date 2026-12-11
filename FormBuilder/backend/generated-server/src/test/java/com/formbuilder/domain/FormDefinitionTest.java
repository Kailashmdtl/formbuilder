package com.formbuilder.domain;

import static com.formbuilder.domain.ApplicationTestSamples.*;
import static com.formbuilder.domain.FormDefinitionTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.formbuilder.web.rest.TestUtil;
import org.junit.jupiter.api.Test;

class FormDefinitionTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(FormDefinition.class);
        FormDefinition formDefinition1 = getFormDefinitionSample1();
        FormDefinition formDefinition2 = new FormDefinition();
        assertThat(formDefinition1).isNotEqualTo(formDefinition2);

        formDefinition2.setId(formDefinition1.getId());
        assertThat(formDefinition1).isEqualTo(formDefinition2);

        formDefinition2 = getFormDefinitionSample2();
        assertThat(formDefinition1).isNotEqualTo(formDefinition2);
    }

    @Test
    void applicationTest() {
        FormDefinition formDefinition = getFormDefinitionRandomSampleGenerator();
        Application applicationBack = getApplicationRandomSampleGenerator();

        formDefinition.setApplication(applicationBack);
        assertThat(formDefinition.getApplication()).isEqualTo(applicationBack);

        formDefinition.application(null);
        assertThat(formDefinition.getApplication()).isNull();
    }
}
