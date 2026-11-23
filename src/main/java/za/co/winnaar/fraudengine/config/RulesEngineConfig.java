package za.co.winnaar.fraudengine.config;

import lombok.extern.slf4j.Slf4j;
import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.jeasy.rules.api.RulesEngineParameters;
import org.jeasy.rules.core.DefaultRulesEngine;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import za.co.winnaar.fraudengine.rule.FraudRule;
import za.co.winnaar.fraudengine.rule.HighValueTransactionRule;
import za.co.winnaar.fraudengine.rule.OddHourTransactionRule;
import za.co.winnaar.fraudengine.rule.RoundNumberStructuringRule;
import za.co.winnaar.fraudengine.rule.UnsupportedCurrencyRule;
import za.co.winnaar.fraudengine.rule.VelocityCheckRule;

import java.util.List;

/**
 * Each rule is a bean built from its own fraud.rules.* config block,
 * only created when that block's enabled flag is true.
 */

@Slf4j
@Configuration
@EnableConfigurationProperties(FraudRuleProperties.class)
public class RulesEngineConfig {

    @Bean
    @ConditionalOnProperty(prefix = "fraud.rules.high-value", name = "enabled", havingValue = "true", matchIfMissing = true)
    public HighValueTransactionRule highValueTransactionRule(FraudRuleProperties properties) {
        return new HighValueTransactionRule(properties.highValue());
    }

    @Bean
    @ConditionalOnProperty(prefix = "fraud.rules.odd-hour", name = "enabled", havingValue = "true", matchIfMissing = true)
    public OddHourTransactionRule oddHourTransactionRule(FraudRuleProperties properties) {
        return new OddHourTransactionRule(properties.oddHour());
    }

    @Bean
    @ConditionalOnProperty(prefix = "fraud.rules.structuring", name = "enabled", havingValue = "true", matchIfMissing = true)
    public RoundNumberStructuringRule roundNumberStructuringRule(FraudRuleProperties properties) {
        return new RoundNumberStructuringRule(properties.structuring());
    }

    @Bean
    @ConditionalOnProperty(prefix = "fraud.rules.velocity", name = "enabled", havingValue = "true", matchIfMissing = true)
    public VelocityCheckRule velocityCheckRule(FraudRuleProperties properties) {
        return new VelocityCheckRule(properties.velocity());
    }

    @Bean
    @ConditionalOnProperty(prefix = "fraud.rules.unsupported-currency", name = "enabled", havingValue = "true", matchIfMissing = true)
    public UnsupportedCurrencyRule unsupportedCurrencyRule(FraudRuleProperties properties) {
        // Supported currencies are the ones with high-value thresholds
        return new UnsupportedCurrencyRule(properties.highValue());
    }

    @Bean
    public Rules fraudRules(ObjectProvider<FraudRule> ruleBeans) {
        List<FraudRule> enabledRules = ruleBeans.orderedStream().toList();

        Rules rules = new Rules();
        for (FraudRule rule : enabledRules) {
            rules.register(rule);
            log.info("Registered fraud rule: {}", rule.getClass().getSimpleName());
        }

        if (enabledRules.isEmpty()) {
            log.warn("No fraud rules enabled under 'fraud.rules' - all transactions will pass unflagged");
        }

        return rules;
    }

    @Bean
    public RulesEngine rulesEngine() {
        RulesEngineParameters parameters = new RulesEngineParameters()
                .skipOnFirstAppliedRule(false)
                .skipOnFirstFailedRule(false);
        return new DefaultRulesEngine(parameters);
    }
}
