package com.formbuilder.repository;

import com.formbuilder.domain.FormSubmission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface FormSubmissionRepository extends JpaRepository<FormSubmission, Long> {
    Page<FormSubmission> findAllByForm_IdOrderBySubmittedAtDesc(Long formId, Pageable pageable);

    long countByForm_Id(Long formId);

    @Modifying
    @Transactional
    @Query("delete from FormSubmission s where s.form.id = :formId")
    void deleteAllByFormId(Long formId);

    @Modifying
    @Transactional
    @Query("delete from FormSubmission s where s.form.id in (select f.id from FormDefinition f where f.application.id = :applicationId)")
    void deleteAllByApplicationId(Long applicationId);
}
