package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

/** One-word reply matching: punctuation and case ignored, other words and digits not. */
class CommandsTest {

    @Test
    void stopVariantsMatch() {
        assertThat(Commands.isStop("STOP")).isTrue();
        assertThat(Commands.isStop(" stop. ")).isTrue();
        assertThat(Commands.isStop("Stop!")).isTrue();
    }

    @Test
    void notStopIsNotStop() {
        assertThat(Commands.isStop("stop 2")).isFalse();
        assertThat(Commands.isStop("stop1")).isFalse();
        assertThat(Commands.isStop("bus stop")).isFalse();
        assertThat(Commands.isStop("ṣ stop")).isFalse();
        assertThat(Commands.isStop("")).isFalse();
    }

    @Test
    void yesVariantsMatch() {
        assertThat(Commands.isYes("Yes.")).isTrue();
        assertThat(Commands.isYes("YES!")).isTrue();
        assertThat(Commands.isYes("y")).isTrue();
        assertThat(Commands.isYes("yes please")).isFalse();
        assertThat(Commands.isYes("no")).isFalse();
    }
}
