package ma.talenthub.reporting.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import ma.talenthub.applications.ApplicationSource;
import ma.talenthub.identity.UserDirectory;
import ma.talenthub.identity.UserView;
import ma.talenthub.offers.OfferCatalog;
import ma.talenthub.offers.OfferView;
import ma.talenthub.shared.audit.AuditTrail;
import ma.talenthub.shared.security.CurrentUser;
import ma.talenthub.shared.web.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Saisie des dépenses, réservée aux administrateurs et aux recruteurs. */
@Service
@Transactional
public class ExpenseService {

    public record Input(UUID offerId, ApplicationSource source, String label, BigDecimal amount, LocalDate spentOn) {
    }

    public record ExpenseView(UUID id, UUID offerId, String offerTitle, ApplicationSource source, String label,
            BigDecimal amount, LocalDate spentOn, String createdByName) {
    }

    private final ExpenseRepository expenses;
    private final OfferCatalog offers;
    private final UserDirectory users;
    private final AuditTrail audit;

    ExpenseService(ExpenseRepository expenses, OfferCatalog offers, UserDirectory users, AuditTrail audit) {
        this.expenses = expenses;
        this.offers = offers;
        this.users = users;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<ExpenseView> list(LocalDate from, LocalDate to, UUID offerId) {
        List<Expense> found = expenses.findBySpentOnBetweenOrderBySpentOnDescCreatedAtDesc(from, to).stream()
                .filter(e -> offerId == null || offerId.equals(e.getOfferId()))
                .toList();
        return views(found);
    }

    public ExpenseView create(Input input, CurrentUser user) {
        if (input.offerId() != null) {
            offers.get(input.offerId());
        }
        Expense expense = expenses.save(new Expense(input.offerId(), input.source(), input.label().strip(),
                input.amount().setScale(2, RoundingMode.HALF_UP), input.spentOn(), user.userId()));
        audit.record("expense.created", "expense", expense.getId(), Map.of("amount", expense.getAmount()));
        return views(List.of(expense)).getFirst();
    }

    public void delete(UUID id) {
        Expense expense = expenses.findById(id)
                .orElseThrow(() -> ApiException.notFound("expense.not_found", "Dépense introuvable"));
        expenses.delete(expense);
        audit.record("expense.deleted", "expense", id, Map.of("amount", expense.getAmount()));
    }

    private List<ExpenseView> views(List<Expense> list) {
        Map<UUID, OfferView> offersById = offers.byIds(
                list.stream().map(Expense::getOfferId).filter(Objects::nonNull).distinct().toList());
        Map<UUID, UserView> usersById = users.byIds(list.stream().map(Expense::getCreatedBy).distinct().toList());
        return list.stream()
                .map(e -> {
                    OfferView offer = e.getOfferId() == null ? null : offersById.get(e.getOfferId());
                    UserView author = usersById.get(e.getCreatedBy());
                    return new ExpenseView(e.getId(), e.getOfferId(), offer == null ? null : offer.title(),
                            e.getSource(), e.getLabel(), e.getAmount(), e.getSpentOn(),
                            author == null ? null : author.fullName());
                })
                .toList();
    }
}
