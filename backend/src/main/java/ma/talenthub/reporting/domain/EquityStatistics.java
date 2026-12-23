package ma.talenthub.reporting.domain;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToDoubleFunction;
import java.util.stream.Collectors;
import ma.talenthub.reporting.domain.EquityViews.Dimension;
import ma.talenthub.reporting.domain.EquityViews.DimensionKey;
import ma.talenthub.reporting.domain.EquityViews.Group;

/** Agrégats par groupe, avec les petits effectifs masqués. */
final class EquityStatistics {

    /** En dessous, un chiffre désignerait presque une personne. */
    static final int MINIMUM_GROUP = 5;

    static final int HIGH_SCORE = 70;
    static final int LOW_SCORE = 40;

    /** Une candidature notée, sans rien qui la relie à une personne. */
    record Sample(int score, boolean interviewed) {
    }

    private EquityStatistics() {
    }

    /**
     * Regroupe les candidatures par valeur ({@code null} : non renseignée). Les groupes trop petits ne
     * sont pas détaillés. Pour les réponses du questionnaire, si leur total reste trop petit, le plus
     * petit groupe visible les rejoint, sinon une soustraction avec le total les révélerait. La ville ou
     * la langue d'une candidature sont déjà lisibles sur sa fiche : les cacher ainsi ne protégerait rien.
     */
    static <T> Dimension dimension(DimensionKey key, List<T> rows, Function<T, String> value,
            Function<T, Sample> sample) {
        Map<String, List<Sample>> groups = new LinkedHashMap<>();
        for (T row : rows) {
            groups.computeIfAbsent(value.apply(row), v -> new ArrayList<>()).add(sample.apply(row));
        }
        List<Map.Entry<String, List<Sample>>> visible = new ArrayList<>(groups.entrySet());
        visible.sort(Comparator.<Map.Entry<String, List<Sample>>>comparingInt(e -> e.getValue().size())
                .reversed()
                .thenComparing(e -> String.valueOf(e.getKey())));
        int hidden = 0;
        while (!visible.isEmpty() && visible.getLast().getValue().size() < MINIMUM_GROUP) {
            hidden += visible.removeLast().getValue().size();
        }
        while (key.selfDeclared() && hidden > 0 && hidden < MINIMUM_GROUP && !visible.isEmpty()) {
            hidden += visible.removeLast().getValue().size();
        }
        List<Group> result = visible.stream().map(e -> group(e.getKey(), e.getValue())).collect(Collectors.toList());
        // Les réponses manquantes viennent en dernier et ne servent pas de point de comparaison.
        result.sort(Comparator.comparing(g -> g.value() == null));
        double bestHigh = best(result, g -> (double) g.high() / g.count());
        double bestInterview = best(result, g -> (double) g.interviewed() / g.count());
        return new Dimension(key, result.stream().map(g -> compared(g, bestHigh, bestInterview)).toList(), hidden);
    }

    private static Group group(String value, List<Sample> samples) {
        int[] scores = samples.stream().mapToInt(Sample::score).sorted().toArray();
        int n = scores.length;
        double median = n % 2 == 1 ? scores[n / 2] : (scores[n / 2 - 1] + scores[n / 2]) / 2.0;
        double mean = samples.stream().mapToInt(Sample::score).average().orElse(0);
        int low = (int) samples.stream().filter(s -> s.score() < LOW_SCORE).count();
        int high = (int) samples.stream().filter(s -> s.score() >= HIGH_SCORE).count();
        int interviewed = (int) samples.stream().filter(Sample::interviewed).count();
        return new Group(value, n, round(mean), round(median), low, n - low - high, high, interviewed, null, null);
    }

    private static double best(List<Group> groups, ToDoubleFunction<Group> share) {
        return groups.stream().filter(g -> g.value() != null).mapToDouble(share).max().orElse(0);
    }

    /** Rapports « des quatre cinquièmes » ; sans objet pour la ligne des réponses manquantes. */
    private static Group compared(Group g, double bestHigh, double bestInterview) {
        Double highRatio = g.value() == null || bestHigh == 0
                ? null
                : round2((double) g.high() / g.count() / bestHigh);
        Double interviewRatio = g.value() == null || bestInterview == 0
                ? null
                : round2((double) g.interviewed() / g.count() / bestInterview);
        return new Group(g.value(), g.count(), g.meanScore(), g.medianScore(), g.low(), g.medium(), g.high(),
                g.interviewed(), highRatio, interviewRatio);
    }

    private static double round(double value) {
        return Math.round(value * 10) / 10.0;
    }

    private static double round2(double value) {
        return Math.round(value * 100) / 100.0;
    }
}
