package ma.talenthub.offers;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

public record LanguageRequirement(@NotNull @Pattern(regexp = "[a-z]{2}") String code, @NotNull LanguageLevel level,
        boolean required) {
}
