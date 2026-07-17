package za.co.winnaar.fraudengine.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Binds fraud.rules from application.yml — a list of fully-qualified
 * rule class names. Add or remove a line here to enable/disable a rule
 */

@ConfigurationProperties(prefix = "fraud")
public class FraudRuleProperties {
    private List<String> rules = new ArrayList<>();

    public List<String> getRules() {
        return rules;
    }

    public void setRules(List<String> rules) {
        this.rules = rules;
    }
}