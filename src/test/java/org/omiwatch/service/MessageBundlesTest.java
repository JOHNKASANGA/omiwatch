package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.omiwatch.domain.Language;

/** Every reply key in English must exist, non-blank, in every other language file. */
class MessageBundlesTest {

    @Test
    void allLanguagesHaveAllKeys() throws Exception {
        Properties en = load(Language.EN);
        for (Language lang : Language.values()) {
            Properties other = load(lang);
            assertThat(other.stringPropertyNames()).as(lang + " keys").isEqualTo(en.stringPropertyNames());
            other.stringPropertyNames().forEach(k ->
                    assertThat(other.getProperty(k)).as(lang + " " + k).isNotBlank());
        }
    }

    private static Properties load(Language lang) throws Exception {
        Properties p = new Properties();
        try (var in = MessageBundlesTest.class.getResourceAsStream("/messages_" + lang.code() + ".properties")) {
            assertThat(in).as("messages_" + lang.code() + ".properties exists").isNotNull();
            p.load(new InputStreamReader(in, StandardCharsets.UTF_8));
        }
        return p;
    }
}
