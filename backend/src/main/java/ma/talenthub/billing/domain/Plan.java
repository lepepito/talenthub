package ma.talenthub.billing.domain;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.math.BigDecimal;
import ma.talenthub.shared.quota.Metric;

/** Forfait proposé par l'éditeur. Une limite nulle veut dire « illimité ». */
@Entity
@Table(name = "plan")
public class Plan {

    public record View(String code, String name, Integer maxActiveOffers, Integer maxUsers,
            Integer maxMonthlyApplications, BigDecimal monthlyPrice, boolean active) {
    }

    @Id
    private String code;
    private String name;
    private Integer maxActiveOffers;
    private Integer maxUsers;
    private Integer maxMonthlyApplications;
    private BigDecimal monthlyPrice;
    private boolean active;
    private int position;
    @Version
    private long version;

    protected Plan() {
    }

    public String getCode() {
        return code;
    }

    String getName() {
        return name;
    }

    BigDecimal getMonthlyPrice() {
        return monthlyPrice;
    }

    boolean isActive() {
        return active;
    }

    Integer limit(Metric metric) {
        return switch (metric) {
            case OFFERS -> maxActiveOffers;
            case USERS -> maxUsers;
            case APPLICATIONS -> maxMonthlyApplications;
        };
    }

    void update(String name, Integer maxActiveOffers, Integer maxUsers, Integer maxMonthlyApplications,
            BigDecimal monthlyPrice, boolean active) {
        this.name = name;
        this.maxActiveOffers = maxActiveOffers;
        this.maxUsers = maxUsers;
        this.maxMonthlyApplications = maxMonthlyApplications;
        this.monthlyPrice = monthlyPrice;
        this.active = active;
    }

    View toView() {
        return new View(code, name, maxActiveOffers, maxUsers, maxMonthlyApplications, monthlyPrice, active);
    }
}
