package ma.talenthub.assessments.domain;

import java.math.BigDecimal;

/** Points obtenus sur une question, et remarque éventuelle du correcteur. */
public record Grade(BigDecimal points, String comment) {
}
