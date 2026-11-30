package za.co.winnaar.fraudengine.config;

import org.jeasy.rules.api.Rule;
import org.jeasy.rules.api.Rules;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Checks the rules get registered from the real application.yml.
 * No database or web server needed.
 */

class RulesEngineConfigTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(RulesEngineConfig.class);

    @Test
    void shippedConfig_registersAllRules() {
        runner.run(context -> {
            assertThat(context).hasNotFailed();
            assertThat(ruleNames(context.getBean(Rules.class))).containsExactlyInAnyOrder(
                    "HighValueTransactionRule",
                    "OddHourTransactionRule",
                    "RoundNumberStructuringRule",
                    "VelocityCheckRule",
                    "UnsupportedCurrencyRule");
        });
    }

    @Test
    void disabledRule_isNotRegistered() {
        runner.withPropertyValues("fraud.rules.velocity.enabled=false")
                .run(context -> assertThat(ruleNames(context.getBean(Rules.class)))
                        .hasSize(4)
                        .doesNotContain("VelocityCheckRule"));
    }

    private List<String> ruleNames(Rules rules) {
        List<String> names = new ArrayList<>();
        for (Rule rule : rules) {
            names.add(rule.getName());
        }
        return names;
    }
}
