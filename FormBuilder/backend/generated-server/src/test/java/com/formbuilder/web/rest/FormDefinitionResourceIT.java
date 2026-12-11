package com.formbuilder.web.rest;

import static com.formbuilder.domain.FormDefinitionAsserts.*;
import static com.formbuilder.web.rest.TestUtil.createUpdateProxyForBean;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.formbuilder.IntegrationTest;
import com.formbuilder.domain.Application;
import com.formbuilder.domain.FormDefinition;
import com.formbuilder.repository.FormDefinitionRepository;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.util.Random;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

/**
 * Integration tests for the {@link FormDefinitionResource} REST controller.
 */
@IntegrationTest
@AutoConfigureMockMvc
@WithMockUser
class FormDefinitionResourceIT {

    private static final String DEFAULT_NAME = "AAAAAAAAAA";
    private static final String UPDATED_NAME = "BBBBBBBBBB";

    private static final String DEFAULT_ATTRIBUTES_JSON = "AAAAAAAAAA";
    private static final String UPDATED_ATTRIBUTES_JSON = "BBBBBBBBBB";

    private static final String DEFAULT_FIELDS_JSON = "AAAAAAAAAA";
    private static final String UPDATED_FIELDS_JSON = "BBBBBBBBBB";

    private static final String DEFAULT_PUBLIC_ID = "AAAAAAAAAA";
    private static final String UPDATED_PUBLIC_ID = "BBBBBBBBBB";

    private static final Boolean DEFAULT_PUBLISHED = false;
    private static final Boolean UPDATED_PUBLISHED = true;

    private static final Instant DEFAULT_PUBLISHED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_PUBLISHED_AT = Instant.ofEpochMilli(1702717565518L);

    private static final Instant DEFAULT_CREATED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_CREATED_AT = Instant.ofEpochMilli(1702717565518L);

    private static final Instant DEFAULT_UPDATED_AT = Instant.ofEpochMilli(0L);
    private static final Instant UPDATED_UPDATED_AT = Instant.ofEpochMilli(1702717565518L);

    private static final String ENTITY_API_URL = "/api/form-definitions";
    private static final String ENTITY_API_URL_ID = ENTITY_API_URL + "/{id}";

    private static final Random random = new Random();
    private static final AtomicLong longCount = new AtomicLong(random.nextInt() + 2L * Integer.MAX_VALUE);

    @Autowired
    private ObjectMapper om;

    @Autowired
    private FormDefinitionRepository formDefinitionRepository;

    @Autowired
    private EntityManager em;

    @Autowired
    private MockMvc restFormDefinitionMockMvc;

    private FormDefinition formDefinition;

    private FormDefinition insertedFormDefinition;

    /**
     * Create an entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static FormDefinition createEntity(EntityManager em) {
        FormDefinition formDefinition = new FormDefinition()
            .name(DEFAULT_NAME)
            .attributesJson(DEFAULT_ATTRIBUTES_JSON)
            .fieldsJson(DEFAULT_FIELDS_JSON)
            .publicId(DEFAULT_PUBLIC_ID)
            .published(DEFAULT_PUBLISHED)
            .publishedAt(DEFAULT_PUBLISHED_AT)
            .createdAt(DEFAULT_CREATED_AT)
            .updatedAt(DEFAULT_UPDATED_AT);
        // Add required entity
        Application application;
        if (TestUtil.findAll(em, Application.class).isEmpty()) {
            application = ApplicationResourceIT.createEntity(em);
            em.persist(application);
            em.flush();
        } else {
            application = TestUtil.findAll(em, Application.class).getFirst();
        }
        formDefinition.setApplication(application);
        return formDefinition;
    }

    /**
     * Create an updated entity for this test.
     *
     * This is a static method, as tests for other entities might also need it,
     * if they test an entity which requires the current entity.
     */
    public static FormDefinition createUpdatedEntity(EntityManager em) {
        FormDefinition updatedFormDefinition = new FormDefinition()
            .name(UPDATED_NAME)
            .attributesJson(UPDATED_ATTRIBUTES_JSON)
            .fieldsJson(UPDATED_FIELDS_JSON)
            .publicId(UPDATED_PUBLIC_ID)
            .published(UPDATED_PUBLISHED)
            .publishedAt(UPDATED_PUBLISHED_AT)
            .createdAt(UPDATED_CREATED_AT)
            .updatedAt(UPDATED_UPDATED_AT);
        // Add required entity
        Application application;
        if (TestUtil.findAll(em, Application.class).isEmpty()) {
            application = ApplicationResourceIT.createUpdatedEntity(em);
            em.persist(application);
            em.flush();
        } else {
            application = TestUtil.findAll(em, Application.class).getFirst();
        }
        updatedFormDefinition.setApplication(application);
        return updatedFormDefinition;
    }

    @BeforeEach
    void initTest() {
        formDefinition = createEntity(em);
    }

    @AfterEach
    void cleanup() {
        if (insertedFormDefinition != null) {
            formDefinitionRepository.delete(insertedFormDefinition);
            insertedFormDefinition = null;
        }
    }

    @Test
    @Transactional
    void createFormDefinition() throws Exception {
        long databaseSizeBeforeCreate = getRepositoryCount();
        // Create the FormDefinition
        var returnedFormDefinition = om.readValue(
            restFormDefinitionMockMvc
                .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(formDefinition)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString(),
            FormDefinition.class
        );

        // Validate the FormDefinition in the database
        assertIncrementedRepositoryCount(databaseSizeBeforeCreate);
        assertFormDefinitionUpdatableFieldsEquals(returnedFormDefinition, getPersistedFormDefinition(returnedFormDefinition));

        insertedFormDefinition = returnedFormDefinition;
    }

    @Test
    @Transactional
    void createFormDefinitionWithExistingId() throws Exception {
        // Create the FormDefinition with an existing ID
        formDefinition.setId(1L);

        long databaseSizeBeforeCreate = getRepositoryCount();

        // An entity with an existing ID cannot be created, so this API call must fail
        restFormDefinitionMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(formDefinition)))
            .andExpect(status().isBadRequest());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeCreate);
    }

    @Test
    @Transactional
    void checkNameIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        formDefinition.setName(null);

        // Create the FormDefinition, which fails.

        restFormDefinitionMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(formDefinition)))
            .andExpect(status().isBadRequest());

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    @Transactional
    void checkPublishedIsRequired() throws Exception {
        long databaseSizeBeforeTest = getRepositoryCount();
        // set the field null
        formDefinition.setPublished(null);

        // Create the FormDefinition, which fails.

        restFormDefinitionMockMvc
            .perform(post(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(formDefinition)))
            .andExpect(status().isBadRequest());

        assertSameRepositoryCount(databaseSizeBeforeTest);
    }

    @Test
    @Transactional
    void getAllFormDefinitions() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        // Get all the formDefinitionList
        restFormDefinitionMockMvc
            .perform(get(ENTITY_API_URL + "?sort=id,desc"))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.[*].id").value(hasItem(formDefinition.getId().intValue())))
            .andExpect(jsonPath("$.[*].name").value(hasItem(DEFAULT_NAME)))
            .andExpect(jsonPath("$.[*].attributesJson").value(hasItem(DEFAULT_ATTRIBUTES_JSON)))
            .andExpect(jsonPath("$.[*].fieldsJson").value(hasItem(DEFAULT_FIELDS_JSON)))
            .andExpect(jsonPath("$.[*].publicId").value(hasItem(DEFAULT_PUBLIC_ID)))
            .andExpect(jsonPath("$.[*].published").value(hasItem(DEFAULT_PUBLISHED)))
            .andExpect(jsonPath("$.[*].publishedAt").value(hasItem(DEFAULT_PUBLISHED_AT.toString())))
            .andExpect(jsonPath("$.[*].createdAt").value(hasItem(DEFAULT_CREATED_AT.toString())))
            .andExpect(jsonPath("$.[*].updatedAt").value(hasItem(DEFAULT_UPDATED_AT.toString())));
    }

    @Test
    @Transactional
    void getFormDefinition() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        // Get the formDefinition
        restFormDefinitionMockMvc
            .perform(get(ENTITY_API_URL_ID, formDefinition.getId()))
            .andExpect(status().isOk())
            .andExpect(content().contentType(MediaType.APPLICATION_JSON_VALUE))
            .andExpect(jsonPath("$.id").value(formDefinition.getId().intValue()))
            .andExpect(jsonPath("$.name").value(DEFAULT_NAME))
            .andExpect(jsonPath("$.attributesJson").value(DEFAULT_ATTRIBUTES_JSON))
            .andExpect(jsonPath("$.fieldsJson").value(DEFAULT_FIELDS_JSON))
            .andExpect(jsonPath("$.publicId").value(DEFAULT_PUBLIC_ID))
            .andExpect(jsonPath("$.published").value(DEFAULT_PUBLISHED))
            .andExpect(jsonPath("$.publishedAt").value(DEFAULT_PUBLISHED_AT.toString()))
            .andExpect(jsonPath("$.createdAt").value(DEFAULT_CREATED_AT.toString()))
            .andExpect(jsonPath("$.updatedAt").value(DEFAULT_UPDATED_AT.toString()));
    }

    @Test
    @Transactional
    void getNonExistingFormDefinition() throws Exception {
        // Get the formDefinition
        restFormDefinitionMockMvc.perform(get(ENTITY_API_URL_ID, Long.MAX_VALUE)).andExpect(status().isNotFound());
    }

    @Test
    @Transactional
    void putExistingFormDefinition() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the formDefinition
        FormDefinition updatedFormDefinition = formDefinitionRepository.findById(formDefinition.getId()).orElseThrow();
        // Disconnect from session so that the updates on updatedFormDefinition are not directly saved in db
        em.detach(updatedFormDefinition);
        updatedFormDefinition
            .name(UPDATED_NAME)
            .attributesJson(UPDATED_ATTRIBUTES_JSON)
            .fieldsJson(UPDATED_FIELDS_JSON)
            .publicId(UPDATED_PUBLIC_ID)
            .published(UPDATED_PUBLISHED)
            .publishedAt(UPDATED_PUBLISHED_AT)
            .createdAt(UPDATED_CREATED_AT)
            .updatedAt(UPDATED_UPDATED_AT);

        restFormDefinitionMockMvc
            .perform(
                put(ENTITY_API_URL_ID, updatedFormDefinition.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(updatedFormDefinition))
            )
            .andExpect(status().isOk());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertPersistedFormDefinitionToMatchAllProperties(updatedFormDefinition);
    }

    @Test
    @Transactional
    void putNonExistingFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(
                put(ENTITY_API_URL_ID, formDefinition.getId())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(formDefinition))
            )
            .andExpect(status().isBadRequest());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void putWithIdMismatchFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(
                put(ENTITY_API_URL_ID, longCount.incrementAndGet())
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(om.writeValueAsBytes(formDefinition))
            )
            .andExpect(status().isBadRequest());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void putWithMissingIdPathParamFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(put(ENTITY_API_URL).contentType(MediaType.APPLICATION_JSON).content(om.writeValueAsBytes(formDefinition)))
            .andExpect(status().isMethodNotAllowed());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void partialUpdateFormDefinitionWithPatch() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the formDefinition using partial update
        FormDefinition partialUpdatedFormDefinition = new FormDefinition();
        partialUpdatedFormDefinition.setId(formDefinition.getId());

        partialUpdatedFormDefinition
            .name(UPDATED_NAME)
            .publicId(UPDATED_PUBLIC_ID)
            .published(UPDATED_PUBLISHED)
            .publishedAt(UPDATED_PUBLISHED_AT)
            .updatedAt(UPDATED_UPDATED_AT);

        restFormDefinitionMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, partialUpdatedFormDefinition.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(partialUpdatedFormDefinition))
            )
            .andExpect(status().isOk());

        // Validate the FormDefinition in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertFormDefinitionUpdatableFieldsEquals(
            createUpdateProxyForBean(partialUpdatedFormDefinition, formDefinition),
            getPersistedFormDefinition(formDefinition)
        );
    }

    @Test
    @Transactional
    void fullUpdateFormDefinitionWithPatch() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        long databaseSizeBeforeUpdate = getRepositoryCount();

        // Update the formDefinition using partial update
        FormDefinition partialUpdatedFormDefinition = new FormDefinition();
        partialUpdatedFormDefinition.setId(formDefinition.getId());

        partialUpdatedFormDefinition
            .name(UPDATED_NAME)
            .attributesJson(UPDATED_ATTRIBUTES_JSON)
            .fieldsJson(UPDATED_FIELDS_JSON)
            .publicId(UPDATED_PUBLIC_ID)
            .published(UPDATED_PUBLISHED)
            .publishedAt(UPDATED_PUBLISHED_AT)
            .createdAt(UPDATED_CREATED_AT)
            .updatedAt(UPDATED_UPDATED_AT);

        restFormDefinitionMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, partialUpdatedFormDefinition.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(partialUpdatedFormDefinition))
            )
            .andExpect(status().isOk());

        // Validate the FormDefinition in the database

        assertSameRepositoryCount(databaseSizeBeforeUpdate);
        assertFormDefinitionUpdatableFieldsEquals(partialUpdatedFormDefinition, getPersistedFormDefinition(partialUpdatedFormDefinition));
    }

    @Test
    @Transactional
    void patchNonExistingFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If the entity doesn't have an ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, formDefinition.getId())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(formDefinition))
            )
            .andExpect(status().isBadRequest());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void patchWithIdMismatchFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(
                patch(ENTITY_API_URL_ID, longCount.incrementAndGet())
                    .contentType("application/merge-patch+json")
                    .content(om.writeValueAsBytes(formDefinition))
            )
            .andExpect(status().isBadRequest());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void patchWithMissingIdPathParamFormDefinition() throws Exception {
        long databaseSizeBeforeUpdate = getRepositoryCount();
        formDefinition.setId(longCount.incrementAndGet());

        // If url ID doesn't match entity ID, it will throw BadRequestAlertException
        restFormDefinitionMockMvc
            .perform(patch(ENTITY_API_URL).contentType("application/merge-patch+json").content(om.writeValueAsBytes(formDefinition)))
            .andExpect(status().isMethodNotAllowed());

        // Validate the FormDefinition in the database
        assertSameRepositoryCount(databaseSizeBeforeUpdate);
    }

    @Test
    @Transactional
    void deleteFormDefinition() throws Exception {
        // Initialize the database
        insertedFormDefinition = formDefinitionRepository.saveAndFlush(formDefinition);

        long databaseSizeBeforeDelete = getRepositoryCount();

        // Delete the formDefinition
        restFormDefinitionMockMvc
            .perform(delete(ENTITY_API_URL_ID, formDefinition.getId()).accept(MediaType.APPLICATION_JSON))
            .andExpect(status().isNoContent());

        // Validate the database contains one less item
        assertDecrementedRepositoryCount(databaseSizeBeforeDelete);
    }

    protected long getRepositoryCount() {
        return formDefinitionRepository.count();
    }

    protected void assertIncrementedRepositoryCount(long countBefore) {
        assertThat(countBefore + 1).isEqualTo(getRepositoryCount());
    }

    protected void assertDecrementedRepositoryCount(long countBefore) {
        assertThat(countBefore - 1).isEqualTo(getRepositoryCount());
    }

    protected void assertSameRepositoryCount(long countBefore) {
        assertThat(countBefore).isEqualTo(getRepositoryCount());
    }

    protected FormDefinition getPersistedFormDefinition(FormDefinition formDefinition) {
        return formDefinitionRepository.findById(formDefinition.getId()).orElseThrow();
    }

    protected void assertPersistedFormDefinitionToMatchAllProperties(FormDefinition expectedFormDefinition) {
        assertFormDefinitionAllPropertiesEquals(expectedFormDefinition, getPersistedFormDefinition(expectedFormDefinition));
    }

    protected void assertPersistedFormDefinitionToMatchUpdatableProperties(FormDefinition expectedFormDefinition) {
        assertFormDefinitionAllUpdatablePropertiesEquals(expectedFormDefinition, getPersistedFormDefinition(expectedFormDefinition));
    }
}
