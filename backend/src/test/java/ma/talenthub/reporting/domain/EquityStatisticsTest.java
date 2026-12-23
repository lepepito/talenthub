package ma.talenthub.reporting.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import ma.talenthub.reporting.domain.EquityStatistics.Sample;
import ma.talenthub.reporting.domain.EquityViews.Dimension;
import ma.talenthub.reporting.domain.EquityViews.DimensionKey;
import ma.talenthub.reporting.domain.EquityViews.Group;
import org.junit.jupiter.api.Test;

class EquityStatisticsTest {

    @Test
    void aSmallDeclaredGroupTakesTheSmallestVisibleOneWithIt() {
        Dimension gender = dimension(DimensionKey.GENDER, rows("FEMALE", 20, "MALE", 8, null, 3));

        assertThat(gender.groups()).extracting(Group::value).containsExactly("FEMALE");
        assertThat(gender.hidden()).isEqualTo(11);
    }

    @Test
    void anAttributeAlreadyOnTheFileOnlyHidesWhatIsTooSmallToMeanAnything() {
        Dimension language = dimension(DimensionKey.LANGUAGE, rows("fr", 20, "ar", 2));

        assertThat(language.groups()).extracting(Group::value).containsExactly("fr");
        assertThat(language.hidden()).isEqualTo(2);
    }

    @Test
    void missingAnswersAreListedLastAndNeverTheReference() {
        Dimension gender = dimension(DimensionKey.GENDER, rows(null, 30, "MALE", 6, "FEMALE", 5));

        assertThat(gender.groups()).extracting(Group::value).containsExactly("MALE", "FEMALE", null);
        assertThat(gender.groups().getLast().highRatio()).isNull();
        assertThat(gender.hidden()).isZero();
    }

    private static Dimension dimension(DimensionKey key, List<String> values) {
        return EquityStatistics.dimension(key, values, v -> v, v -> new Sample(75, false));
    }

    /** Paires « valeur, effectif » ; une valeur nulle est une réponse manquante. */
    private static List<String> rows(Object... pairs) {
        List<String> rows = new ArrayList<>();
        for (int i = 0; i < pairs.length; i += 2) {
            rows.addAll(Collections.nCopies((Integer) pairs[i + 1], (String) pairs[i]));
        }
        return rows;
    }
}
