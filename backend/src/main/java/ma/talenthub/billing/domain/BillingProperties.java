package ma.talenthub.billing.domain;

import java.math.BigDecimal;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * @param trialPlan forfait dont dispose une entreprise pendant son essai
 * @param trialDays durée de l'essai gratuit
 * @param vatRate   TVA, en pourcentage
 */
@ConfigurationProperties("talenthub.billing")
public record BillingProperties(String trialPlan, int trialDays, BigDecimal vatRate) {
}
