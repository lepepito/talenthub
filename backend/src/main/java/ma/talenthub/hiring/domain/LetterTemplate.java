package ma.talenthub.hiring.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Un modèle de lettre d'offre propre à l'entreprise. */
@Entity
@Table(name = "letter_template")
public class LetterTemplate extends TenantOwnedEntity {

    private String name;
    private String locale;
    private String body;

    protected LetterTemplate() {
    }

    LetterTemplate(String name, String locale, String body) {
        this.name = name;
        this.locale = locale;
        this.body = body;
    }

    void update(String name, String locale, String body) {
        this.name = name;
        this.locale = locale;
        this.body = body;
    }

    public String getName() {
        return name;
    }

    public String getLocale() {
        return locale;
    }

    public String getBody() {
        return body;
    }
}
