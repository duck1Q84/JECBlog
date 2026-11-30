package jp.ac.jec.jecblog.repository;
import jp.ac.jec.jecblog.dto.AdminUserResponse;
import jp.ac.jec.jecblog.entity.*;
import org.springframework.data.domain.*;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import java.util.Optional;
public interface AdminUserRepository extends Repository<User, Long> {
    String SELECT = "select new jp.ac.jec.jecblog.dto.AdminUserResponse(u.id,u.displayName,u.email,u.role,u.enabled,u.bio,u.avatarUrl,u.createdAt,(select count(a) from Article a where a.author.id=u.id and a.adminDeletedAt is null)) from User u ";
    String FILTER = "where (:q is null or u.displayName like :q escape '!' or u.email like :q escape '!') and (:role is null or u.role=:role) and (:enabled is null or u.enabled=:enabled)";
    @Query(value=SELECT+FILTER, countQuery="select count(u) from User u "+FILTER)
    Page<AdminUserResponse> search(String q, Role role, Boolean enabled, Pageable pageable);
    @Query(SELECT+"where u.id=:id")
    Optional<AdminUserResponse> detail(Long id);
}
