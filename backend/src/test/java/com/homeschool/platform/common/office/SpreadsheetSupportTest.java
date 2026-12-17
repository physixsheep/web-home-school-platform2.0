package com.homeschool.platform.common.office;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class SpreadsheetSupportTest {

    @Test
    void readsBackGeneratedXlsxValues() {
        byte[] bytes = SpreadsheetSupport.writeXlsx(
                "成绩导入",
                List.of(
                        List.of("学号", "分数", "备注"),
                        List.of("S001", "88.5", "正常录入")),
                Set.of(1));
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "scores.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                bytes);

        List<List<String>> rows = SpreadsheetSupport.read(file);

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0)).containsExactly("学号", "分数", "备注");
        assertThat(rows.get(1)).containsExactly("S001", "88.5", "正常录入");
    }

    @Test
    void readsQuotedCsvCells() {
        String csv = "学号,备注\nS002,\"正常,无需复核\"";
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "scores.csv",
                "text/csv",
                csv.getBytes(StandardCharsets.UTF_8));

        List<List<String>> rows = SpreadsheetSupport.read(file);

        assertThat(rows.get(1)).containsExactly("S002", "正常,无需复核");
    }
}
