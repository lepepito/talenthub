package ma.talenthub.identity;

import java.util.UUID;

/** Publié à la création d'une entreprise, dans la même transaction. */
public record CompanyRegistered(UUID companyId, String locale) {
}
