package com.formbuilder.web.rest;

import com.formbuilder.domain.Application;
import com.formbuilder.domain.FormDefinition;
import com.formbuilder.repository.ApplicationRepository;
import com.formbuilder.repository.FormDefinitionRepository;
import com.formbuilder.security.SecurityUtils;
import com.formbuilder.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import tech.jhipster.web.util.HeaderUtil;
import tech.jhipster.web.util.ResponseUtil;

/**
 * REST controller for managing {@link com.formbuilder.domain.FormDefinition}.
 */
@RestController
@RequestMapping("/api/form-definitions")
@Transactional(rollbackFor = Exception.class)
public class FormDefinitionResource {

    private static final Logger LOG = LoggerFactory.getLogger(FormDefinitionResource.class);

    private static final String ENTITY_NAME = "formDefinition";

    @Value("${jhipster.clientApp.name:formBuilder}")
    private String applicationName;

    private final FormDefinitionRepository formDefinitionRepository;

    private final ApplicationRepository applicationRepository;

    public FormDefinitionResource(FormDefinitionRepository formDefinitionRepository, ApplicationRepository applicationRepository) {
        this.formDefinitionRepository = formDefinitionRepository;
        this.applicationRepository = applicationRepository;
    }

    /**
     * {@code POST  /form-definitions} : Create a new formDefinition.
     *
     * @param formDefinition the formDefinition to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new formDefinition, or with status {@code 400 (Bad Request)} if the formDefinition already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<FormDefinition> createFormDefinition(@Valid @RequestBody FormDefinition formDefinition)
        throws URISyntaxException {
        LOG.debug("REST request to save FormDefinition : {}", formDefinition);
        if (formDefinition.getId() != null) {
            throw new BadRequestAlertException("A new formDefinition cannot already have an ID", ENTITY_NAME, "idexists");
        }
        if (formDefinition.getApplication() == null || formDefinition.getApplication().getId() == null) {
            throw new BadRequestAlertException("Application is required", ENTITY_NAME, "applicationrequired");
        }
        Application application = applicationRepository
            .findByIdAndOwnerLogin(formDefinition.getApplication().getId(), currentLogin())
            .orElseThrow(() -> new BadRequestAlertException("Application not found", ENTITY_NAME, "applicationnotfound"));
        formDefinition.setApplication(application);
        formDefinition = formDefinitionRepository.save(formDefinition);
        return ResponseEntity.created(new URI("/api/form-definitions/" + formDefinition.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, formDefinition.getId().toString()))
            .body(formDefinition);
    }

    /**
     * {@code PUT  /form-definitions/:id} : Updates an existing formDefinition.
     *
     * @param id the id of the formDefinition to save.
     * @param formDefinition the formDefinition to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated formDefinition,
     * or with status {@code 400 (Bad Request)} if the formDefinition is not valid,
     * or with status {@code 500 (Internal Server Error)} if the formDefinition couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public ResponseEntity<FormDefinition> updateFormDefinition(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody FormDefinition formDefinition
    ) throws URISyntaxException {
        LOG.debug("REST request to update FormDefinition : {}, {}", id, formDefinition);
        if (formDefinition.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, formDefinition.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        FormDefinition existing = requireOwnedForm(id);

        formDefinition.setApplication(existing.getApplication());
        formDefinition = formDefinitionRepository.save(formDefinition);
        return ResponseEntity.ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, formDefinition.getId().toString()))
            .body(formDefinition);
    }

    /**
     * {@code PATCH  /form-definitions/:id} : Partial updates given fields of an existing formDefinition, field will ignore if it is null
     *
     * @param id the id of the formDefinition to save.
     * @param formDefinition the formDefinition to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated formDefinition,
     * or with status {@code 400 (Bad Request)} if the formDefinition is not valid,
     * or with status {@code 404 (Not Found)} if the formDefinition is not found,
     * or with status {@code 500 (Internal Server Error)} if the formDefinition couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<FormDefinition> partialUpdateFormDefinition(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody FormDefinition formDefinition
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update FormDefinition : {}, {}", id, formDefinition);
        if (formDefinition.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, formDefinition.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        requireOwnedForm(id);

        Optional<FormDefinition> result = formDefinitionRepository
            .findByIdAndApplication_Owner_Login(formDefinition.getId(), currentLogin())
            .map(existingFormDefinition -> {
                updateIfPresent(existingFormDefinition::setName, formDefinition.getName());
                updateIfPresent(existingFormDefinition::setAttributesJson, formDefinition.getAttributesJson());
                updateIfPresent(existingFormDefinition::setFieldsJson, formDefinition.getFieldsJson());
                updateIfPresent(existingFormDefinition::setPublicId, formDefinition.getPublicId());
                updateIfPresent(existingFormDefinition::setPublished, formDefinition.getPublished());
                updateIfPresent(existingFormDefinition::setPublishedAt, formDefinition.getPublishedAt());
                updateIfPresent(existingFormDefinition::setCreatedAt, formDefinition.getCreatedAt());
                updateIfPresent(existingFormDefinition::setUpdatedAt, formDefinition.getUpdatedAt());

                return existingFormDefinition;
            })
            .map(formDefinitionRepository::save);

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, formDefinition.getId().toString())
        );
    }

    /**
     * {@code GET  /form-definitions} : get all the Form Definitions.
     *
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Form Definitions in body.
     */
    @GetMapping("")
    public List<FormDefinition> getAllFormDefinitions() {
        LOG.debug("REST request to get all FormDefinitions");
        return formDefinitionRepository.findAllByApplication_Owner_Login(currentLogin());
    }

    /**
     * {@code GET  /form-definitions/:id} : get the "id" formDefinition.
     *
     * @param id the id of the formDefinition to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the formDefinition, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<FormDefinition> getFormDefinition(@PathVariable("id") Long id) {
        LOG.debug("REST request to get FormDefinition : {}", id);
        Optional<FormDefinition> formDefinition = formDefinitionRepository.findByIdAndApplication_Owner_Login(id, currentLogin());
        return ResponseUtil.wrapOrNotFound(formDefinition);
    }

    /**
     * {@code DELETE  /form-definitions/:id} : delete the "id" formDefinition.
     *
     * @param id the id of the formDefinition to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteFormDefinition(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete FormDefinition : {}", id);
        formDefinitionRepository.delete(requireOwnedForm(id));
        return ResponseEntity.noContent()
            .headers(HeaderUtil.createEntityDeletionAlert(applicationName, true, ENTITY_NAME, id.toString()))
            .build();
    }

    private <T> void updateIfPresent(Consumer<T> setter, T value) {
        if (value != null) {
            setter.accept(value);
        }
    }

    private String currentLogin() {
        return SecurityUtils.getCurrentUserLogin().orElseThrow(() ->
            new BadRequestAlertException("Current user not found", ENTITY_NAME, "usernotfound")
        );
    }

    private FormDefinition requireOwnedForm(Long id) {
        return formDefinitionRepository
            .findByIdAndApplication_Owner_Login(id, currentLogin())
            .orElseThrow(() -> new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
    }
}
