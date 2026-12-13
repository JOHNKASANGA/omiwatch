package org.omiwatch.config;

import java.util.List;
import java.util.Optional;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * The fixed zones agreed with the community (e.g. A = Market Road to the canal).
 * Set in application.properties as omiwatch.zones.ids=A,B,C.
 *
 * @param ids zone ids; compared case-insensitively.
 */
@ConfigurationProperties(prefix = "omiwatch.zones")
public record ZoneProperties(List<String> ids) {

    /** Never null, so callers can loop without checks. */
    public ZoneProperties {
        ids = ids == null ? List.of()
                : ids.stream().map(String::trim).filter(z -> !z.isEmpty()).toList();
    }

    /** True if the text names a configured zone. Unknown or blank -> false. */
    public boolean isValid(String zone) {
        return canonical(zone).isPresent();
    }

    /**
     * The configured spelling of a zone the user typed ("a" -> "A"). Always store
     * this value, so later lookups by exact zone id match.
     */
    public Optional<String> canonical(String zone) {
        if (zone == null) {
            return Optional.empty();
        }
        String typed = zone.trim();
        return ids.stream().filter(z -> z.equalsIgnoreCase(typed)).findFirst();
    }
}
