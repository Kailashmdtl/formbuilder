package com.formbuilder.domain;

import jakarta.persistence.*;
import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * One run of the full-stack code generator for an application. The generated files live in an
 * isolated workspace directory; this row tracks status, log and the produced ZIP.
 */
@Entity
@Table(name = "generation_job")
public class GenerationJob implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public enum Status {
        QUEUED,
        RUNNING,
        SUCCEEDED,
        FAILED,
    }

    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "sequenceGenerator")
    @SequenceGenerator(name = "sequenceGenerator")
    @Column(name = "id")
    private Long id;

    @Column(name = "job_key", length = 36, nullable = false, unique = true)
    private String jobKey;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Application application;

    @Column(name = "owner_login", length = 100, nullable = false)
    private String ownerLogin;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", length = 20, nullable = false)
    private Status status;

    @Column(name = "current_step", length = 200)
    private String currentStep;

    @Column(name = "verify_build", nullable = false)
    private Boolean verifyBuild = false;

    @Lob
    @Column(name = "spec_json")
    private String specJson;

    @Lob
    @Column(name = "jdl")
    private String jdl;

    @Lob
    @Column(name = "log")
    private String log;

    @Column(name = "error_message", length = 2000)
    private String errorMessage;

    @Column(name = "zip_path", length = 1000)
    private String zipPath;

    @Column(name = "zip_size")
    private Long zipSize;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "started_at")
    private Instant startedAt;

    @Column(name = "finished_at")
    private Instant finishedAt;

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getJobKey() {
        return jobKey;
    }

    public void setJobKey(String jobKey) {
        this.jobKey = jobKey;
    }

    public Application getApplication() {
        return application;
    }

    public void setApplication(Application application) {
        this.application = application;
    }

    public String getOwnerLogin() {
        return ownerLogin;
    }

    public void setOwnerLogin(String ownerLogin) {
        this.ownerLogin = ownerLogin;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public String getCurrentStep() {
        return currentStep;
    }

    public void setCurrentStep(String currentStep) {
        this.currentStep = currentStep;
    }

    public Boolean getVerifyBuild() {
        return verifyBuild;
    }

    public void setVerifyBuild(Boolean verifyBuild) {
        this.verifyBuild = verifyBuild;
    }

    public String getSpecJson() {
        return specJson;
    }

    public void setSpecJson(String specJson) {
        this.specJson = specJson;
    }

    public String getJdl() {
        return jdl;
    }

    public void setJdl(String jdl) {
        this.jdl = jdl;
    }

    public String getLog() {
        return log;
    }

    public void setLog(String log) {
        this.log = log;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getZipPath() {
        return zipPath;
    }

    public void setZipPath(String zipPath) {
        this.zipPath = zipPath;
    }

    public Long getZipSize() {
        return zipSize;
    }

    public void setZipSize(Long zipSize) {
        this.zipSize = zipSize;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getStartedAt() {
        return startedAt;
    }

    public void setStartedAt(Instant startedAt) {
        this.startedAt = startedAt;
    }

    public Instant getFinishedAt() {
        return finishedAt;
    }

    public void setFinishedAt(Instant finishedAt) {
        this.finishedAt = finishedAt;
    }
}
