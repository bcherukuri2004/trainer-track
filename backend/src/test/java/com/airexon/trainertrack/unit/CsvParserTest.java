package com.airexon.trainertrack.unit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;

import com.airexon.trainertrack.importer.CsvParser;
import com.airexon.trainertrack.importer.CsvParser.CsvException;

class CsvParserTest {

    @Test
    void simpleRowsWithCrlfLfAndBom() {
        assertThat(CsvParser.parse("\uFEFFa,b\r\n1,2\n3,4")).containsExactly(List.of("a", "b"), List.of("1", "2"),
                List.of("3", "4"));
    }

    @Test
    void quotedFieldsWithCommasQuotesAndNewlines() {
        assertThat(CsvParser.parse("name,note\n\"Rao, K\",\"said \"\"hi\"\"\nthen left\"\n"))
                .containsExactly(List.of("name", "note"), List.of("Rao, K", "said \"hi\"\nthen left"));
    }

    @Test
    void emptyFieldsAndTrailingComma() {
        assertThat(CsvParser.parse("a,b,c\n1,,\n")).containsExactly(List.of("a", "b", "c"), List.of("1", "", ""));
        assertThat(CsvParser.parse("\"\"")).containsExactly(List.of(""));
    }

    @Test
    void skipsBlankLinesButKeepsWhitespaceOnlyFields() {
        assertThat(CsvParser.parse("a\n\n\r\n1\n   \n")).containsExactly(List.of("a"), List.of("1"));
    }

    @Test
    void loneCarriageReturnEndsALine() {
        assertThat(CsvParser.parse("a\r1\r2")).containsExactly(List.of("a"), List.of("1"), List.of("2"));
    }

    @Test
    void nullAndEmpty() {
        assertThat(CsvParser.parse(null)).isEmpty();
        assertThat(CsvParser.parse("")).isEmpty();
        assertThat(CsvParser.parse("\uFEFF")).isEmpty();
    }

    @Test
    void malformedInputNamesTheLine() {
        assertThatThrownBy(() -> CsvParser.parse("a\n\"unclosed,1\n2")).isInstanceOf(CsvException.class)
                .hasMessageContaining("Line 2");
        assertThatThrownBy(() -> CsvParser.parse("a\n\"x\"y")).isInstanceOf(CsvException.class)
                .hasMessageContaining("after a closing quote");
    }

    @Test
    void quoteInsideAnUnquotedFieldIsLiteral() {
        assertThat(CsvParser.parse("6\" screen,=HYPERLINK(\"x\")")).containsExactly(List.of("6\" screen", "=HYPERLINK(\"x\")"));
    }

    @Test
    void unicodeSurvives() {
        assertThat(CsvParser.parse("శ్రీనివాస్,café,😀")).containsExactly(List.of("శ్రీనివాస్", "café", "😀"));
    }

    @Test
    void largeInputIsLinear() {
        StringBuilder sb = new StringBuilder("a,b\n");
        for (int i = 0; i < 50_000; i++) {
            sb.append("\"x,").append(i).append("\",y\n");
        }
        long t = System.nanoTime();
        assertThat(CsvParser.parse(sb.toString())).hasSize(50_001);
        assertThat((System.nanoTime() - t) / 1_000_000).isLessThan(2000);
    }
}
