package __PKG__.repository;

import __PKG__.domain.SubmissionHistory;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface SubmissionHistoryRepository extends JpaRepository<SubmissionHistory, Long> {
    List<SubmissionHistory> findAllBySubmission_IdOrderByCreatedAtAsc(Long submissionId);

    long countByActorAndActionIn(String actor, List<String> actions);

    @Modifying
    @Query("delete from SubmissionHistory h where h.submission.id = :submissionId")
    void deleteAllBySubmissionId(Long submissionId);
}
