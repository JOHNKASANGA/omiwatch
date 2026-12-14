package org.omiwatch.service;

import java.time.Clock;
import java.util.Locale;
import java.util.Optional;
import org.omiwatch.config.ZoneProperties;
import org.omiwatch.domain.Language;
import org.omiwatch.domain.Person;
import org.omiwatch.domain.SignupStep;
import org.omiwatch.repo.PersonRepository;
import org.springframework.stereotype.Service;

/**
 * The signup conversation: consent (YES) -> language (1/2/3) -> zone.
 * A wrong answer gets the same question again.
 */
@Service
public class SignupHandler {

    private final PersonRepository people;
    private final ZoneProperties zones;
    private final Messages messages;
    private final Clock clock;

    public SignupHandler(PersonRepository people, ZoneProperties zones, Messages messages, Clock clock) {
        this.people = people;
        this.zones = zones;
        this.messages = messages;
        this.clock = clock;
    }

    /**
     * Unknown number. Only YES creates a row (with consent time); anything else
     * gets the welcome and consent question, and nothing is stored.
     */
    public String handleNew(String phone, String body) {
        if (!Commands.isYes(body)) {
            return messages.get("welcome.consent", null);
        }
        Person person = new Person(phone);
        person.setConsentAt(clock.instant());
        people.save(person);
        return messages.get("language.ask", null);
    }

    /** A person part-way through signup (step LANGUAGE or ZONE). */
    public String handleStep(Person person, String body) {
        return switch (person.getSignupStep()) {
            case LANGUAGE -> chooseLanguage(person, body);
            case ZONE -> chooseZone(person, body);
            case DONE -> messages.get("already.signed", person.getLanguage(), person.getZone());
        };
    }

    /** 1/2/3 (or the language name) sets the language and asks for the zone. */
    private String chooseLanguage(Person person, String body) {
        Optional<Language> chosen = parseLanguage(body);
        if (chosen.isEmpty()) {
            return messages.get("language.ask", null);
        }
        person.setLanguage(chosen.get());
        person.setSignupStep(SignupStep.ZONE);
        return messages.get("zone.ask", person.getLanguage(), zoneList());
    }

    /** A configured zone finishes signup; anything else gets the list again. */
    private String chooseZone(Person person, String body) {
        Optional<String> zone = zones.canonical(body);
        if (zone.isEmpty()) {
            return messages.get("zone.invalid", person.getLanguage(), zoneList());
        }
        person.setZone(zone.get());
        person.setSignupStep(SignupStep.DONE);
        return messages.get("signup.done", person.getLanguage(), zone.get());
    }

    private String zoneList() {
        return String.join(", ", zones.ids());
    }

    /** Accepts 1/2/3 or the language name in English. */
    static Optional<Language> parseLanguage(String body) {
        return switch (body.trim().toLowerCase(Locale.ROOT)) {
            case "1", "english" -> Optional.of(Language.EN);
            case "2", "yoruba", "yorùbá" -> Optional.of(Language.YO);
            case "3", "pidgin" -> Optional.of(Language.PCM);
            default -> Optional.empty();
        };
    }
}
