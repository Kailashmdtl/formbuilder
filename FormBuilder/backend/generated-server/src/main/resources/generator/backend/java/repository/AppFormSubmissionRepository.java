package __PKG__.repository;

import __PKG__.domain.AppFormSubmission;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface AppFormSubmissionRepository extends JpaRepository<AppFormSubmission, Long>, JpaSpecificationExecutor<AppFormSubmission> {
    Optional<AppFormSubmission> findByFormKeyAndRecordId(String formKey, Long recordId);

    List<AppFormSubmission> findAllByFormKeyAndOwner_Id(String formKey, Long ownerId);

    List<AppFormSubmission> findAllByFormKey(String formKey);

    List<AppFormSubmission> findAllByFormKeyIn(Collection<String> formKeys);

    long countByOwner_Id(Long ownerId);

    @Query("select s.formKey, s.status, count(s) from AppFormSubmission s where s.owner.id = :ownerId group by s.formKey, s.status")
    List<Object[]> countsForOwner(Long ownerId);

    @Query("select s.formKey, s.status, count(s) from AppFormSubmission s group by s.formKey, s.status")
    List<Object[]> countsAll();

    @Query("select count(distinct s.owner.id) from AppFormSubmission s where s.formKey in :formKeys")
    long countOwnersIn(Collection<String> formKeys);
}
