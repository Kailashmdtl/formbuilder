package __PKG__.repository;

import __PKG__.domain.AdminFormPermission;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

@Repository
public interface AdminFormPermissionRepository extends JpaRepository<AdminFormPermission, Long> {
    List<AdminFormPermission> findAllByAdmin_Id(Long adminId);

    Optional<AdminFormPermission> findByAdmin_IdAndFormKey(Long adminId, String formKey);

    @Modifying
    @Query("delete from AdminFormPermission p where p.admin.id = :adminId")
    void deleteAllByAdminId(Long adminId);
}
