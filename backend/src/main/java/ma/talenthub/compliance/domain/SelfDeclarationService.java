package ma.talenthub.compliance.domain;

import java.util.List;
import java.util.UUID;
import ma.talenthub.compliance.SelfDeclarations;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Conserve les réponses au questionnaire ; l'effacement les supprime, même des statistiques. */
@Service
@Transactional
@Order(35)
class SelfDeclarationService implements SelfDeclarations, PersonalData {

    record Reponse(String genre, String tranche) {
    }

    private final SelfDeclarationRepository declarations;

    SelfDeclarationService(SelfDeclarationRepository declarations) {
        this.declarations = declarations;
    }

    @Override
    public void record(UUID applicationId, Declaration declaration) {
        if (declaration == null || declaration.empty() || declarations.existsByApplicationId(applicationId)) {
            return;
        }
        declarations.save(new SelfDeclaration(applicationId, declaration.gender(), declaration.ageRange()));
    }

    @Override
    public String section() {
        return "questionnaire_equite";
    }

    @Override
    @Transactional(readOnly = true)
    public Object export(DataSubject subject) {
        return declarations.findByApplicationIdIn(subject.applicationIds()).stream()
                .map(d -> new Reponse(d.gender() == null ? null : d.gender().name(),
                        d.ageRange() == null ? null : d.ageRange().name()))
                .toList();
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        declarations.deleteAll(declarations.findByApplicationIdIn(subject.applicationIds()));
    }
}
