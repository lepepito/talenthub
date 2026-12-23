package ma.talenthub.parsing.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.YearMonth;
import ma.talenthub.parsing.TextFolding;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class DateRangesTest {

    private static final YearMonth NOW = YearMonth.of(2026, 12);

    @ParameterizedTest
    @CsvSource(delimiter = ';', textBlock = """
            Janvier 2023 - Présent          ; 2023-01 ;         ; 48
            06/2021 - 08/2021               ; 2021-06 ; 2021-08 ; 3
            01/06/2021 au 31/08/2021        ; 2021-06 ; 2021-08 ; 3
            2019-2021                       ; 2019-01 ; 2021-01 ; 24
            juillet - août 2024             ; 2024-07 ; 2024-08 ; 2
            Depuis mars 2022                ; 2022-03 ;         ; 58
            Sept. 2020 – Oct. 2020          ; 2020-09 ; 2020-10 ; 2
            from Jan 2022 to Mar 2023       ; 2022-01 ; 2023-03 ; 15
            يناير 2021 - ديسمبر 2021        ; 2021-01 ; 2021-12 ; 12
            منذ 2025                        ; 2025-01 ;         ; 24
            de 2022 à ce jour               ; 2022-01 ;         ; 60
            """)
    void readsCommonWritings(String line, String start, String end, int months) {
        var ranges = DateRanges.find(TextFolding.fold(line), NOW);

        assertThat(ranges).hasSize(1);
        assertThat(ranges.getFirst().start()).hasToString(start);
        assertThat(ranges.getFirst().end() == null ? null : ranges.getFirst().end().toString()).isEqualTo(end);
        assertThat(ranges.getFirst().months()).isEqualTo(months);
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', textBlock = """
            Java 8 et Spring 6
            Tél. 06 12 20 19 21
            2021 - 2019
            Promotion 2024
            """)
    void ignoresWhatIsNotAPeriod(String line) {
        assertThat(DateRanges.find(TextFolding.fold(line), NOW)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource(delimiter = ';', textBlock = """
            2019 - 2021 ; 2020 - 2022 ; 36
            2019 - 2021 ; 2023 - 2024 ; 36
            """)
    void countsOverlappingPeriodsOnce(String first, String second, int months) {
        var ranges = new java.util.ArrayList<>(DateRanges.find(first, NOW));
        ranges.addAll(DateRanges.find(second, NOW));

        assertThat(DateRanges.totalMonths(ranges)).isEqualTo(months);
    }
}
