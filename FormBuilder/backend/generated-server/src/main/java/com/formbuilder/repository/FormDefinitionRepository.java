package com.formbuilder.repository;

import com.formbuilder.domain.FormDefinition;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.stereotype.Repository;

/**
 * Spring Data JPA repository for the FormDefinition entity.
 */
@SuppressWarnings("unused")
@Repository
public interface FormDefinitionRepository extends JpaRepository<FormDefinition, Long> {
    List<FormDefinition> findAllByApplication_Owner_Login(String login);

    List<FormDefinition> findAllByApplication_IdOrderByCreatedAtDesc(Long applicationId);

    Optional<FormDefinition> findByIdAndApplication_Owner_Login(Long id, String login);

    Optional<FormDefinition> findByPublicIdAndPublishedTrue(String publicId);

    long countByApplication_Id(Long applicationId);

    void deleteAllByApplication_Id(Long applicationId);
}
