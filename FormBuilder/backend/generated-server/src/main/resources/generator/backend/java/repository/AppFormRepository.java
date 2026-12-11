package __PKG__.repository;

import __PKG__.domain.AppForm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface AppFormRepository extends JpaRepository<AppForm, String> {
    java.util.List<AppForm> findAllByOrderBySortOrderAsc();
}
