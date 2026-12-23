package ma.talenthub.candidates;

import java.util.List;

public record PossibleDuplicate(CandidateView candidate, List<DuplicateReason> reasons) {
}
