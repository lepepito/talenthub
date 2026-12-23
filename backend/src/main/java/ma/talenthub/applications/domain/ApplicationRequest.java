package ma.talenthub.applications.domain;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.Map;
import java.util.UUID;
import ma.talenthub.applications.Availability;
import ma.talenthub.compliance.AgeRange;
import ma.talenthub.compliance.Gender;

/**
 * Formulaire de candidature du site carrière.
 *
 * @param website champ invisible : rempli seulement par les robots
 * @param gender  questionnaire d'équité facultatif (C6) ; {@code null} : sans réponse
 */
public record ApplicationRequest(
        @NotBlank @Size(max = 80) String firstName,
        @NotBlank @Size(max = 80) String lastName,
        @NotBlank @Email @Size(max = 254) String email,
        @Size(max = 40) @Pattern(regexp = "[0-9+ ().-]*") String phone,
        @Size(max = 80) String city,
        @Size(max = 5000) String coverLetter,
        @Size(max = 10) Map<UUID, @Size(max = 2000) String> answers,
        boolean consent,
        boolean talentPool,
        @Size(max = 60) String source,
        @Pattern(regexp = "fr|ar|en") String locale,
        @Size(max = 200) String website,
        @Min(0) @Max(10_000_000) Integer expectedSalary,
        Availability availability,
        Gender gender,
        AgeRange ageRange) {

    public ApplicationRequest {
        // Une adresse collée avec une espace reste valable.
        email = email == null ? null : email.strip();
    }
}
