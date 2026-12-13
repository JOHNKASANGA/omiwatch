package org.omiwatch.domain;

/** Alert languages. The code matches the messages_<code>.properties file name. */
public enum Language {
    EN("en"), YO("yo"), PCM("pcm");

    private final String code;

    Language(String code) {
        this.code = code;
    }

    /** File-name code, e.g. "yo" for messages_yo.properties. */
    public String code() {
        return code;
    }
}
