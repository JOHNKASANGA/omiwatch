package org.omiwatch.service;

import java.util.Locale;
import org.omiwatch.domain.Language;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

/**
 * Looks up user-facing text in messages_<lang>.properties, so no reply text is
 * hard-coded and adding a language means adding one file.
 */
@Service
public class Messages {

    private final MessageSource source;

    public Messages(MessageSource source) {
        this.source = source;
    }

    /** Text for key in the given language (English if none chosen yet); args fill {0}, {1}... */
    public String get(String key, Language language, Object... args) {
        Language lang = language == null ? Language.EN : language;
        return source.getMessage(key, args, Locale.forLanguageTag(lang.code()));
    }

    /** Coordinator text (English only), from coordinator.properties. */
    public String coordinator(String key, Object... args) {
        return source.getMessage(key, args, Locale.ENGLISH);
    }
}
