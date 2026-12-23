package ma.talenthub.messaging.domain;

import com.samskivert.mustache.DefaultCollector;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;
import com.samskivert.mustache.Template;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import ma.talenthub.shared.web.ApiException;

/**
 * Remplit les variables « {{…}} » d'un modèle. Mustache n'a pas de logique ni d'accès au code :
 * un modèle écrit par une entreprise ne peut rien exécuter.
 */
final class TemplateRenderer {

    static final Set<String> VARIABLES = Set.of("candidate.firstName", "candidate.lastName", "offer.title",
            "company.name", "stage.name", "trackingUrl", "sender.name", "interview.date", "interview.duration",
            "interview.mode", "interview.place", "interview.slots", "interview.note", "interview.reason",
            "recruiterUrl", "dataUrl", "loginUrl");

    /** Ne lit que des dictionnaires : aucune méthode d'un objet Java ne peut être appelée. */
    private static final Mustache.Compiler COMPILER = Mustache.compiler()
            .escapeHTML(false)
            .defaultValue("")
            // « {{#interview.place}}…{{/interview.place}} » : le passage disparaît si la valeur est vide.
            .emptyStringIsFalse(true)
            .withCollector(new DefaultCollector() {
                @Override
                public Mustache.VariableFetcher createFetcher(Object context, String name) {
                    return context instanceof Map<?, ?> ? super.createFetcher(context, name) : null;
                }
            });

    private TemplateRenderer() {
    }

    static String render(String template, Map<String, String> values) {
        Map<String, Object> context = new HashMap<>();
        values.forEach((key, value) -> {
            int dot = key.indexOf('.');
            if (dot < 0) {
                context.put(key, value);
            } else {
                @SuppressWarnings("unchecked")
                Map<String, Object> group = (Map<String, Object>) context.computeIfAbsent(key.substring(0, dot),
                        k -> new HashMap<String, Object>());
                group.put(key.substring(dot + 1), value);
            }
        });
        return compile(template).execute(context);
    }

    /** Variables utilisées mais inconnues, à signaler à l'auteur du modèle. */
    static List<String> unknownVariables(String template) {
        Set<String> used = new LinkedHashSet<>();
        compile(template).visit(new Mustache.Visitor() {
            @Override
            public void visitText(String text) {
            }

            @Override
            public void visitVariable(String name) {
                used.add(name);
            }

            @Override
            public boolean visitInclude(String name) {
                used.add("> " + name);
                return false;
            }

            @Override
            public boolean visitSection(String name) {
                used.add(name);
                return true;
            }

            @Override
            public boolean visitInvertedSection(String name) {
                used.add(name);
                return true;
            }
        });
        List<String> unknown = new ArrayList<>(used);
        unknown.removeAll(VARIABLES);
        return unknown;
    }

    private static Template compile(String template) {
        try {
            return COMPILER.compile(template);
        } catch (MustacheException e) {
            throw ApiException.badRequest("template.invalid", "Le modèle contient une erreur de syntaxe");
        }
    }
}
