package com.formbuilder.repository;

import com.formbuilder.domain.GenerationJob;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public interface GenerationJobRepository extends JpaRepository<GenerationJob, Long> {
    List<GenerationJob> findTop20ByApplication_IdAndOwnerLoginOrderByCreatedAtDesc(Long applicationId, String ownerLogin);

    Optional<GenerationJob> findByJobKeyAndOwnerLogin(String jobKey, String ownerLogin);

    Optional<GenerationJob> findByJobKey(String jobKey);

    long countByOwnerLoginAndStatusIn(String ownerLogin, Collection<GenerationJob.Status> statuses);

    List<GenerationJob> findAllByApplication_Id(Long applicationId);

    List<GenerationJob> findAllByStatusIn(Collection<GenerationJob.Status> statuses);

    @Modifying
    @Transactional
    @Query("delete from GenerationJob j where j.application.id = :applicationId")
    void deleteAllByApplicationId(Long applicationId);
}
