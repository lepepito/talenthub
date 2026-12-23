package ma.talenthub.identity.infra;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ProblemWriter;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * Accès de support : lecture seule, sans télécharger les fichiers des candidats, et chaque page
 * consultée est inscrite au journal de l'entreprise avant d'être servie.
 */
class SupportAccessFilter extends OncePerRequestFilter {

    private static final Set<String> READ_METHODS = Set.of("GET", "HEAD");

    /** CV, pièces jointes et exports de données : pas nécessaires pour aider, jamais ouverts par le support. */
    private static final List<Pattern> FILES = List.of(
            Pattern.compile("/api/v1/applications/[^/]+/documents/.*"),
            Pattern.compile("/api/v1/notes/attachments/.*"),
            Pattern.compile("/api/v1/candidates/[^/]+/export"),
            Pattern.compile("/api/v1/sharing/received/[^/]+/cv"));

    private final AuditTrail audit;
    private final ProblemWriter problems;

    SupportAccessFilter(AuditTrail audit, ProblemWriter problems) {
        this.audit = audit;
        this.problems = problems;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        CurrentUser user = CurrentUser.fromContext().orElse(null);
        if (user == null || !user.support()) {
            chain.doFilter(request, response);
            return;
        }
        String path = request.getRequestURI().substring(request.getContextPath().length());
        if (!READ_METHODS.contains(request.getMethod())) {
            problems.write(response, HttpStatus.FORBIDDEN, "support.read_only",
                    "L'accès de support est en lecture seule");
            return;
        }
        if (FILES.stream().anyMatch(p -> p.matcher(path).matches())) {
            problems.write(response, HttpStatus.FORBIDDEN, "support.restricted",
                    "Les fichiers des candidats ne sont pas accessibles au support");
            return;
        }
        // Le chemin seul : les paramètres peuvent contenir un nom ou une adresse recherchés.
        audit.record("support.viewed", "company", user.tenantId(), Map.of("path", path));
        chain.doFilter(request, response);
    }
}
