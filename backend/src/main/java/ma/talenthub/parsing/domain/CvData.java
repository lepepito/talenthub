package ma.talenthub.parsing.domain;

import java.time.Instant;
import java.util.Optional;
import ma.talenthub.candidates.Candidates;
import ma.talenthub.parsing.CvAnalyses;
import ma.talenthub.parsing.CvAnalysisView;
import ma.talenthub.parsing.CvProfile;
import ma.talenthub.shared.privacy.DataSubject;
import ma.talenthub.shared.privacy.Erasure;
import ma.talenthub.shared.privacy.PersonalData;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Ce que l'analyse automatique a tiré des CV. */
@Component
@Order(50)
class CvData implements PersonalData {

    record Lecture(String document, Instant le, boolean corrigeeParUnRecruteur, CvProfile profil) {
    }

    private final Candidates candidates;
    private final CvAnalyses analyses;

    CvData(Candidates candidates, CvAnalyses analyses) {
        this.candidates = candidates;
        this.analyses = analyses;
    }

    @Override
    public String section() {
        return "lecture_des_cv";
    }

    @Override
    public Object export(DataSubject subject) {
        return subject.profileIds().stream()
                .flatMap(id -> candidates.documents(id).stream())
                .map(document -> analyses.find(document.id())
                        .filter(a -> a.status() == CvAnalysisView.Status.DONE)
                        .map(a -> new Lecture(document.filename(), a.analyzedAt(), a.edited(), a.profile())))
                .flatMap(Optional::stream)
                .toList();
    }

    @Override
    public void erase(DataSubject subject, Erasure reason) {
        // Les analyses disparaissent avec les documents, supprimés par le module des candidats.
    }
}
