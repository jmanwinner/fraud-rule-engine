package za.co.winnaar.fraudengine.config;

import org.jeasy.rules.api.Rules;
import org.jeasy.rules.api.RulesEngine;
import org.jeasy.rules.api.RulesEngineParameters;
import org.jeasy.rules.core.DefaultRulesEngine;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
@EnableConfigurationProperties(FraudRuleProperties.class)
public class RulesEngineConfig {

    private static final Logger log = LoggerFactory.getLogger(RulesEngineConfig.class);

    @Bean
    public Rules fraudRules(FraudRuleProperties properties) {
        Rules rules = new Rules();

        for (String className : properties.getRules()) {
            rules.register(instantiate(className));
            log.info("Registered fraud rule: {}", className);
        }

        if (properties.getRules().isEmpty()) {
            log.warn("No fraud rules configured under 'fraud.rules' - all transactions will pass unflagged");
        }

        return rules;
    }

    private Object instantiate(String className) {
        try {
            Class<?> clazz = Class.forName(className);
            return clazz.getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(
                    "Failed to register fraud rule '%s' - check the class name is correct, " +
                    "on the classpath, and has a public no-arg constructor".formatted(className), e);
        }
    }

    @Bean
    public RulesEngine rulesEngine() {
        RulesEngineParameters parameters = new RulesEngineParameters()
                .skipOnFirstAppliedRule(false)
                .skipOnFirstFailedRule(false);
        return new DefaultRulesEngine(parameters);
    }
}