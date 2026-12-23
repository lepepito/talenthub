package ma.talenthub.messaging.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ma.talenthub.shared.persistence.TenantOwnedEntity;

/** Modèle propre à une entreprise : réécriture d'un modèle fourni, ou modèle personnalisé. */
@Entity
@Table(name = "message_template")
public class MessageTemplate extends TenantOwnedEntity {

    private String templateKey;
    private String locale;
    private String name;
    private String subject;
    private String body;

    protected MessageTemplate() {
    }

    MessageTemplate(String templateKey, String locale) {
        this.templateKey = templateKey;
        this.locale = locale;
    }

    void write(String name, String subject, String body) {
        this.name = name;
        this.subject = subject;
        this.body = body;
    }

    String templateKey() {
        return templateKey;
    }

    String locale() {
        return locale;
    }

    String name() {
        return name;
    }

    String subject() {
        return subject;
    }

    String body() {
        return body;
    }
}
