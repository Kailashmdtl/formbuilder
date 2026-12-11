package com.formbuilder.domain;

import static com.formbuilder.domain.ApplicationTestSamples.*;
import static com.formbuilder.domain.FormDefinitionTestSamples.*;
import static org.assertj.core.api.Assertions.assertThat;

import com.formbuilder.web.rest.TestUtil;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ApplicationTest {

    @Test
    void equalsVerifier() throws Exception {
        TestUtil.equalsVerifier(Application.class);
        Application application1 = getApplicationSample1();
        Application application2 = new Application();
        assertThat(application1).isNotEqualTo(application2);

        application2.setId(application1.getId());
        assertThat(application1).isEqualTo(application2);

        application2 = getApplicationSample2();
        assertThat(application1).isNotEqualTo(application2);
    }

    @Test
    void formsTest() {
        Application application = getApplicationRandomSampleGenerator();
        FormDefinition formDefinitionBack = getFormDefinitionRandomSampleGenerator();

        application.addForms(formDefinitionBack);
        assertThat(application.getFormses()).containsOnly(formDefinitionBack);
        assertThat(formDefinitionBack.getApplication()).isEqualTo(application);

        application.removeForms(formDefinitionBack);
        assertThat(application.getFormses()).doesNotContain(formDefinitionBack);
        assertThat(formDefinitionBack.getApplication()).isNull();

        application.formses(new HashSet<>(Set.of(formDefinitionBack)));
        assertThat(application.getFormses()).containsOnly(formDefinitionBack);
        assertThat(formDefinitionBack.getApplication()).isEqualTo(application);

        application.setFormses(new HashSet<>());
        assertThat(application.getFormses()).doesNotContain(formDefinitionBack);
        assertThat(formDefinitionBack.getApplication()).isNull();
    }
}
