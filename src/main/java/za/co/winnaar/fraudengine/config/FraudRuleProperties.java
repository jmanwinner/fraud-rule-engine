package za.co.winnaar.fraudengine.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.List;

/**
 * Binds fraud.rules from application.yml — a list of fully-qualified
 * rule class names. Add or remove a line here to enable/disable a rule
 */

@Getter
@Setter
@ConfigurationProperties(prefix = "fraud")
public class FraudRuleProperties {
    private List<String> rules = new ArrayList<>();
}
