package jp.ac.jec.jecblog.service;
import jp.ac.jec.jecblog.dto.*;
import jp.ac.jec.jecblog.entity.*;
import jp.ac.jec.jecblog.repository.*;
import jp.ac.jec.jecblog.exception.AdminUserException;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
@Service
@RequiredArgsConstructor
public class AdminUserService {
    private final AdminUserRepository overview;
    private final UserRepository users;
    private final EntityManager em;
    @Transactional(readOnly=true)
    public AdminUserPage list(String q, Role role, Boolean enabled, int page, int size) {
        if (page<0 || size<1 || size>100 || (long)page*size>Integer.MAX_VALUE || q!=null && q.length()>100) throw new AdminUserException(400,"INVALID_REQUEST");
        String pattern=q==null || q.isBlank()?null:"%"+q.strip().replace("!","!!").replace("%","!%").replace("_","!_").replace("[","![")+"%";
        var result=overview.search(pattern,role,enabled,PageRequest.of(page,size,Sort.by(Sort.Order.desc("createdAt"),Sort.Order.desc("id"))));
        return new AdminUserPage(result.getContent(),result.getTotalElements(),result.getTotalPages(),page,size);
    }
    @Transactional(readOnly=true)
    public AdminUserResponse detail(long id) { validateId(id); return overview.detail(id).orElseThrow(()->new AdminUserException(404,"USER_NOT_FOUND")); }
    @Transactional(isolation=org.springframework.transaction.annotation.Isolation.READ_COMMITTED)
    public AdminUserResponse change(long actorId, long actorVersion, long id, Role role, Boolean enabled) {
        validateId(id);
        users.findFirstByOrderByIdAsc().orElseThrow(()->new AdminUserException(401,"UNAUTHORIZED"));
        // Re-read after obtaining the shared DB lock: authentication may predate a concurrent change.
        var actor=users.lockById(actorId).orElseThrow(()->new AdminUserException(401,"UNAUTHORIZED")); em.refresh(actor);
        if (actor.getAuthVersion()!=actorVersion) throw new AdminUserException(401,"UNAUTHORIZED");
        if (!actor.isEnabled() || actor.getRole()!=Role.ADMIN) throw new AdminUserException(403,"FORBIDDEN");
        var target=users.lockById(id).orElseThrow(()->new AdminUserException(404,"USER_NOT_FOUND")); em.refresh(target);
        if (actorId==id && (role==Role.USER || Boolean.FALSE.equals(enabled))) throw new AdminUserException(409,"SELF_ADMIN_CHANGE");
        boolean removes=target.isEnabled() && target.getRole()==Role.ADMIN && (role==Role.USER || Boolean.FALSE.equals(enabled));
        if (removes && users.countByRoleAndEnabledTrue(Role.ADMIN)<=1) throw new AdminUserException(409,"LAST_ACTIVE_ADMIN");
        if (role!=null) target.changeRole(role);
        if (enabled!=null) target.changeEnabled(enabled);
        users.flush();
        return detail(id);
    }
    private void validateId(long id) { if(id<1) throw new AdminUserException(400,"INVALID_REQUEST"); }
}
