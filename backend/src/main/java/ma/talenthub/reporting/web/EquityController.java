package ma.talenthub.reporting.web;

import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.UUID;
import ma.talenthub.reporting.domain.EquityService;
import ma.talenthub.reporting.domain.EquityViews;
import ma.talenthub.shared.security.CurrentUser;
import org.springframework.context.annotation.Profile;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Contrôle d'équité, réservé à l'administrateur de l'entreprise. */
@RestController
@Profile("api")
@RequestMapping("/api/v1")
@Tag(name = "Pilotage")
class EquityController {

    private final EquityService equity;

    EquityController(EquityService equity) {
        this.equity = equity;
    }

    @GetMapping("/equity")
    @PreAuthorize("hasRole('COMPANY_ADMIN')")
    EquityViews.EquityReport report(@RequestParam(required = false) UUID offerId, CurrentUser user) {
        return equity.report(offerId, user);
    }
}
