package __PKG__.repository;

import __PKG__.domain.PasswordResetToken;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PasswordResetTokenRepository extends JpaRepository<PasswordResetToken, Long> {
    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    List<PasswordResetToken> findAllByUser_IdAndPurposeAndUsedAtIsNull(Long userId, String purpose);

    List<PasswordResetToken> findAllByUser_Id(Long userId);
}
