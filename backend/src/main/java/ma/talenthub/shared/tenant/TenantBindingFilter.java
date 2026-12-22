package ma.talenthub.shared.tenant;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.web.filter.OncePerRequestFilter;

/** Pose l'entreprise de l'utilisateur connecté pour toute la durée de sa requête. */
public class TenantBindingFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var user = CurrentUser.fromContext();
        if (user.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        try {
            TenantContext.call(user.get().tenantId(), () -> {
                chain.doFilter(request, response);
                return null;
            });
        } catch (IOException | ServletException | RuntimeException e) {
            throw e;
        } catch (Exception e) {
            throw new ServletException(e);
        }
    }
}
