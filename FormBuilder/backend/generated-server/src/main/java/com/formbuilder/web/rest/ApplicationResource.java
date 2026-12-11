package com.formbuilder.web.rest;

import com.formbuilder.domain.Application;
import com.formbuilder.domain.User;
import com.formbuilder.repository.ApplicationRepository;
import com.formbuilder.repository.FormDefinitionRepository;
import com.formbuilder.repository.UserRepository;
import com.formbuilder.security.SecurityUtils;
import com.formbuilder.web.rest.errors.BadRequestAlertException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import java.net.URI;
import java.net.URISyntaxException;
import java.time.Instant;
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
 * REST controller for managing {@link com.formbuilder.domain.Application}.
 */
@RestController
@RequestMapping("/api/applications")
@Transactional(rollbackFor = Exception.class)
public class ApplicationResource {

    private static final Logger LOG = LoggerFactory.getLogger(ApplicationResource.class);

    private static final String ENTITY_NAME = "application";

    @Value("${jhipster.clientApp.name:formBuilder}")
    private String applicationName;

    private final ApplicationRepository applicationRepository;

    private final FormDefinitionRepository formDefinitionRepository;

    private final UserRepository userRepository;

    private final com.formbuilder.service.generator.GenerationService generationService;

    private final com.formbuilder.repository.FormSubmissionRepository submissionRepository;

    public ApplicationResource(
        ApplicationRepository applicationRepository,
        FormDefinitionRepository formDefinitionRepository,
        UserRepository userRepository,
        com.formbuilder.service.generator.GenerationService generationService,
        com.formbuilder.repository.FormSubmissionRepository submissionRepository
    ) {
        this.generationService = generationService;
        this.submissionRepository = submissionRepository;
        this.applicationRepository = applicationRepository;
        this.formDefinitionRepository = formDefinitionRepository;
        this.userRepository = userRepository;
    }

    /**
     * {@code POST  /applications} : Create a new application.
     *
     * @param application the application to create.
     * @return the {@link ResponseEntity} with status {@code 201 (Created)} and with body the new application, or with status {@code 400 (Bad Request)} if the application already has an ID.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PostMapping("")
    public ResponseEntity<Application> createApplication(@Valid @RequestBody Application application) throws URISyntaxException {
        LOG.debug("REST request to save Application : {}", application);
        if (application.getId() != null) {
            throw new BadRequestAlertException("A new application cannot already have an ID", ENTITY_NAME, "idexists");
        }
        application.setOwner(currentUser());
        application.setCreatedAt(Instant.now());
        application.setUpdatedAt(application.getCreatedAt());
        application = applicationRepository.save(application);
        application.setFormCount(0);
        return ResponseEntity.created(new URI("/api/applications/" + application.getId()))
            .headers(HeaderUtil.createEntityCreationAlert(applicationName, true, ENTITY_NAME, application.getId().toString()))
            .body(application);
    }

    /**
     * {@code PUT  /applications/:id} : Updates an existing application.
     *
     * @param id the id of the application to save.
     * @param application the application to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated application,
     * or with status {@code 400 (Bad Request)} if the application is not valid,
     * or with status {@code 500 (Internal Server Error)} if the application couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PutMapping("/{id}")
    public ResponseEntity<Application> updateApplication(
        @PathVariable(value = "id", required = false) final Long id,
        @Valid @RequestBody Application application
    ) throws URISyntaxException {
        LOG.debug("REST request to update Application : {}, {}", id, application);
        if (application.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, application.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        Optional<Application> existing = applicationRepository.findByIdAndOwnerLogin(id, currentLogin());
        if (existing.isEmpty()) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        application.setOwner(existing.get().getOwner());
        application.setCreatedAt(existing.get().getCreatedAt());
        application.setUpdatedAt(Instant.now());
        application = applicationRepository.save(application);
        application.setFormCount(formDefinitionRepository.countByApplication_Id(id));
        return ResponseEntity.ok()
            .headers(HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, application.getId().toString()))
            .body(application);
    }

    /**
     * {@code PATCH  /applications/:id} : Partial updates given fields of an existing application, field will ignore if it is null
     *
     * @param id the id of the application to save.
     * @param application the application to update.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the updated application,
     * or with status {@code 400 (Bad Request)} if the application is not valid,
     * or with status {@code 404 (Not Found)} if the application is not found,
     * or with status {@code 500 (Internal Server Error)} if the application couldn't be updated.
     * @throws URISyntaxException if the Location URI syntax is incorrect.
     */
    @PatchMapping(value = "/{id}", consumes = { "application/json", "application/merge-patch+json" })
    public ResponseEntity<Application> partialUpdateApplication(
        @PathVariable(value = "id", required = false) final Long id,
        @NotNull @RequestBody Application application
    ) throws URISyntaxException {
        LOG.debug("REST request to partially update Application : {}, {}", id, application);
        if (application.getId() == null) {
            throw new BadRequestAlertException("Invalid id", ENTITY_NAME, "idnull");
        }
        if (!Objects.equals(id, application.getId())) {
            throw new BadRequestAlertException("Invalid ID", ENTITY_NAME, "idinvalid");
        }

        if (applicationRepository.findByIdAndOwnerLogin(id, currentLogin()).isEmpty()) {
            throw new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound");
        }

        Optional<Application> result = applicationRepository
            .findByIdAndOwnerLogin(application.getId(), currentLogin())
            .map(existingApplication -> {
                updateIfPresent(existingApplication::setName, application.getName());
                updateIfPresent(existingApplication::setDescription, application.getDescription());
                existingApplication.setUpdatedAt(Instant.now());

                return existingApplication;
            })
            .map(applicationRepository::save);

        return ResponseUtil.wrapOrNotFound(
            result,
            HeaderUtil.createEntityUpdateAlert(applicationName, true, ENTITY_NAME, application.getId().toString())
        );
    }

    /**
     * {@code GET  /applications} : get all the Applications.
     *
     * @param eagerload flag to eager load entities from relationships (This is applicable for many-to-many).
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and the list of Applications in body.
     */
    @GetMapping("")
    public List<Application> getAllApplications(
        @RequestParam(name = "eagerload", required = false, defaultValue = "true") boolean eagerload
    ) {
        LOG.debug("REST request to get all Applications");
        List<Application> applications = applicationRepository.findByOwnerIsCurrentUser();
        applications.forEach(application -> application.setFormCount(formDefinitionRepository.countByApplication_Id(application.getId())));
        return applications;
    }

    /**
     * {@code GET  /applications/:id} : get the "id" application.
     *
     * @param id the id of the application to retrieve.
     * @return the {@link ResponseEntity} with status {@code 200 (OK)} and with body the application, or with status {@code 404 (Not Found)}.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Application> getApplication(@PathVariable("id") Long id) {
        LOG.debug("REST request to get Application : {}", id);
        Optional<Application> application = applicationRepository.findByIdAndOwnerLogin(id, currentLogin());
        application.ifPresent(value -> value.setFormCount(formDefinitionRepository.countByApplication_Id(value.getId())));
        return ResponseUtil.wrapOrNotFound(application);
    }

    /**
     * {@code DELETE  /applications/:id} : delete the "id" application.
     *
     * @param id the id of the application to delete.
     * @return the {@link ResponseEntity} with status {@code 204 (NO_CONTENT)}.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteApplication(@PathVariable("id") Long id) {
        LOG.debug("REST request to delete Application : {}", id);
        Application application = applicationRepository
            .findByIdAndOwnerLogin(id, currentLogin())
            .orElseThrow(() -> new BadRequestAlertException("Entity not found", ENTITY_NAME, "idnotfound"));
        generationService.deleteAllForApplication(id);
        submissionRepository.deleteAllByApplicationId(id);
        formDefinitionRepository.deleteAllByApplication_Id(id);
        applicationRepository.delete(application);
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

    private User currentUser() {
        return userRepository
            .findOneByLogin(currentLogin())
            .orElseThrow(() -> new BadRequestAlertException("Current user not found", ENTITY_NAME, "usernotfound"));
    }
}
