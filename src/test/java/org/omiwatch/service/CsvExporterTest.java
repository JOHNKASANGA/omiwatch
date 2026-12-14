package org.omiwatch.service;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.omiwatch.config.ExportProperties;

/** CSV helpers: formula guard for every starter, quoting, masking edge cases, header-only output. */
class CsvExporterTest {

    @Test
    void everyFormulaStarterIsNeutralised() {
        for (String v : List.of("=1+1", "+1", "-2+3", "@SUM(A1)", "\tx", "\rx")) {
            assertThat(CsvExporter.field(v)).startsWith("\"'");
        }
        assertThat(CsvExporter.field("plain")).isEqualTo("\"plain\"");
        assertThat(CsvExporter.field("a \"b\", c")).isEqualTo("\"a \"\"b\"\", c\"");
        assertThat(CsvExporter.field(null)).isEqualTo("\"\"");
    }

    @Test
    void maskEdgeCases() {
        assertThat(CsvExporter.mask("whatsapp:+2348012345678")).isEqualTo("234******5678");
        assertThat(CsvExporter.mask("+1234567")).isEqualTo("***");
        assertThat(CsvExporter.mask(null)).isEmpty();
    }

    @Test
    void emptyTableIsHeaderOnly() {
        assertThat(CsvExporter.csv(List.of("a", "b"), List.of())).isEqualTo("\"a\",\"b\"\r\n");
    }

    @Test
    void blankTokenDoesNotEnableExport() {
        assertThat(new ExportProperties(" ".repeat(20)).isEnabled()).isFalse();
        assertThat(new ExportProperties("0123456789abcdef").isEnabled()).isTrue();
        assertThat(new ExportProperties("  0123456789abcdef  ").matches("0123456789abcdef")).isTrue();
    }
}
