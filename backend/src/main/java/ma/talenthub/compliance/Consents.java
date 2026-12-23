package ma.talenthub.compliance;

import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Registre des consentements des candidats (E2). */
public interface Consents {

    /** Version du texte présenté au candidat ; à changer quand le texte change. */
    String TEXT_VERSION = "2026-12";

    void grant(UUID candidateId, UUID applicationId, ConsentPurpose purpose, String locale);

    /** Accord recueilli par une autre entreprise qui transmet le profil : sans adresse réseau. */
    void relay(UUID candidateId, UUID applicationId, ConsentPurpose purpose, String locale);

    List<ConsentView> of(UUID candidateId);

    /** Parmi ces candidats, ceux dont l'accord pour cette finalité est en cours. */
    Set<UUID> consenting(Collection<UUID> candidateIds, ConsentPurpose purpose);

    /** Retrait d'un consentement : la preuve reste, datée de son retrait. */
    void withdraw(UUID candidateId, ConsentPurpose purpose);

    /** Fusion de profils : les consentements suivent le profil conservé, preuves comprises. */
    void reassign(UUID fromCandidateId, UUID toCandidateId);
}
