package ma.talenthub.shared.tenant;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * Entreprise (locataire) du traitement en cours.
 *
 * <p>La valeur est portée par un {@link ScopedValue} : elle n'existe que pendant le bloc qui l'a
 * posée, elle ne peut donc pas « fuir » d'une requête vers la suivante sur le même thread.
 */
public final class TenantContext {

    private static final ScopedValue<UUID> CURRENT = ScopedValue.newInstance();

    private TenantContext() {
    }

    public static Optional<UUID> current() {
        return CURRENT.isBound() ? Optional.of(CURRENT.get()) : Optional.empty();
    }

    public static UUID require() {
        return current().orElseThrow(() -> new IllegalStateException("Aucune entreprise dans le contexte"));
    }

    public static <R, X extends Throwable> R call(UUID tenantId, ScopedValue.CallableOp<? extends R, X> operation)
            throws X {
        return ScopedValue.where(CURRENT, Objects.requireNonNull(tenantId, "tenantId")).call(operation);
    }

    public static void run(UUID tenantId, Runnable task) {
        ScopedValue.where(CURRENT, Objects.requireNonNull(tenantId, "tenantId")).run(task);
    }
}
