package ma.talenthub.identity.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import java.time.Instant;
import ma.talenthub.identity.UserView;
import ma.talenthub.shared.persistence.TenantOwnedEntity;
import ma.talenthub.shared.security.Role;

@Entity
@Table(name = "app_user")
public class UserAccount extends TenantOwnedEntity {

    private String email;
    private String passwordHash;
    private String fullName;
    @Enumerated(EnumType.STRING)
    private Role role;
    private boolean active = true;
    private String locale;
    private Instant lastLoginAt;

    protected UserAccount() {
    }

    public UserAccount(String email, String passwordHash, String fullName, Role role, String locale) {
        this.email = email;
        this.passwordHash = passwordHash;
        this.fullName = fullName;
        this.role = role;
        this.locale = locale;
    }

    public void recordLogin(Instant at) {
        this.lastLoginAt = at;
    }

    public void changeRole(Role role) {
        this.role = role;
    }

    public void setActive(boolean active) {
        this.active = active;
    }

    public void changePassword(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getFullName() {
        return fullName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public UserView toView() {
        return new UserView(getId(), email, fullName, role, active, locale, getCreatedAt(), lastLoginAt);
    }
}
