package ma.talenthub.messaging.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.talenthub.shared.text.Placeholders;

/**
 * Remplit les variables « {{…}} » d'un modèle. Mustache n'a pas de logique ni d'accès au code :
 * un modèle écrit par une entreprise ne peut rien exécuter.
 */
final class TemplateRenderer {

    static final Set<String> VARIABLES = Set.of("candidate.firstName", "candidate.lastName", "offer.title",
            "company.name", "stage.name", "trackingUrl", "sender.name", "interview.date", "interview.duration",
            "interview.mode", "interview.place", "interview.slots", "interview.note", "interview.reason",
            "recruiterUrl", "dataUrl", "loginUrl", "signatureUrl", "signature.code", "letter.respondBy", "testUrl",
            "test.title", "test.duration", "test.expires", "shareUrl", "client.name", "agency.name", "share.answer");

    private TemplateRenderer() {
    }

    static String render(String template, Map<String, String> values) {
        return Placeholders.render(template, values);
    }

    /** Variables utilisées mais inconnues, à signaler à l'auteur du modèle. */
    static List<String> unknownVariables(String template) {
        List<String> unknown = new ArrayList<>(Placeholders.used(template));
        unknown.removeAll(VARIABLES);
        return unknown;
    }
}
