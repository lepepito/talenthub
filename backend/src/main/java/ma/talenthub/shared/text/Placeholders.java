package ma.talenthub.shared.text;

import com.samskivert.mustache.DefaultCollector;
import com.samskivert.mustache.Mustache;
import com.samskivert.mustache.MustacheException;
import com.samskivert.mustache.Template;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import ma.talenthub.shared.web.ApiException;

/**
 * Textes à variables écrits par les entreprises (messages, lettres) : « {{candidate.firstName}} »,
 * et « {{#trialPeriod}}…{{/trialPeriod}} » pour un passage qui disparaît si la valeur est vide.
 */
public final class Placeholders {

    /** Ne lit que des dictionnaires : aucune méthode d'un objet Java ne peut être appelée. */
    private static final Mustache.Compiler COMPILER = Mustache.compiler()
            .escapeHTML(false)
            .defaultValue("")
            .emptyStringIsFalse(true)
            .withCollector(new DefaultCollector() {
                @Override
                public Mustache.VariableFetcher createFetcher(Object context, String name) {
                    return context instanceof Map<?, ?> ? super.createFetcher(context, name) : null;
                }
            });

    private Placeholders() {
    }

    /** Les noms avec un point (« offer.title ») forment des groupes. */
    public static String render(String template, Map<String, String> values) {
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

    /** Variables et sections utilisées, dans l'ordre. */
    public static Set<String> used(String template) {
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
        return used;
    }

    private static Template compile(String template) {
        try {
            return COMPILER.compile(template);
        } catch (MustacheException e) {
            throw ApiException.badRequest("template.invalid", "Le modèle contient une erreur de syntaxe");
        }
    }
}
