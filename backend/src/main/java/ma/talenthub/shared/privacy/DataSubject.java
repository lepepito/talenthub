package ma.talenthub.shared.privacy;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.UUID;

/** La personne concernée : sa fiche, les profils réunis avec elle et ses candidatures. */
public record DataSubject(UUID candidateId, Set<UUID> profileIds, Set<UUID> applicationIds) {

    public static DataSubject of(UUID candidateId) {
        return new DataSubject(candidateId, Set.of(candidateId), Set.of());
    }

    public DataSubject withProfiles(Set<UUID> ids) {
        Set<UUID> all = new LinkedHashSet<>(profileIds);
        all.addAll(ids);
        return new DataSubject(candidateId, all, applicationIds);
    }

    public DataSubject withApplications(Set<UUID> ids) {
        Set<UUID> all = new LinkedHashSet<>(applicationIds);
        all.addAll(ids);
        return new DataSubject(candidateId, profileIds, all);
    }
}
