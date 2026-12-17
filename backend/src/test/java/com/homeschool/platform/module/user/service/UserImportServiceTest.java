package com.homeschool.platform.module.user.service;

import com.homeschool.platform.module.user.dto.CreateUserRequest;
import com.homeschool.platform.module.user.vo.UserImportResultVO;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserImportServiceTest {

    @Test
    void importsInlineStringXlsxRow() throws Exception {
        UserAdminService userAdminService = mock(UserAdminService.class);
        Validator validator = mock(Validator.class);
        doReturn(Collections.emptySet())
                .when(validator)
                .validate(any(CreateUserRequest.class));
        when(userAdminService.create(any(CreateUserRequest.class), eq(1L)))
                .thenReturn(99L);

        UserImportService service = new UserImportService(userAdminService, validator);
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "users.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                xlsxWithOneUser());

        UserImportResultVO result = service.importFile(file, 1L);

        assertThat(result.totalRows()).isEqualTo(1);
        assertThat(result.successCount()).isEqualTo(1);
        assertThat(result.failureCount()).isZero();
        verify(userAdminService).create(any(CreateUserRequest.class), eq(1L));
    }

    private byte[] xlsxWithOneUser() throws Exception {
        StringBuilder header = new StringBuilder();
        for (int i = 0; i < UserImportService.HEADERS.length; i++) {
            header.append(inlineCell(columnName(i) + "1", UserImportService.HEADERS[i]));
        }
        String[] values = {
                "xlsx_parent",
                "XlsxPass1",
                "XLSX Parent",
                "PARENT",
                "13912345678",
                "xlsx@example.test",
                "", "", "", "", "", "", "", "", ""
        };
        StringBuilder row = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            row.append(inlineCell(columnName(i) + "2", values[i]));
        }
        String sheet = """
                <?xml version="1.0" encoding="UTF-8"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
                  <sheetData><row r="1">%s</row><row r="2">%s</row></sheetData>
                </worksheet>
                """.formatted(header, row);

        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            put(zip, "xl/workbook.xml", """
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="用户导入" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                    """);
            put(zip, "xl/_rels/workbook.xml.rels", """
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                    """);
            put(zip, "xl/worksheets/sheet1.xml", sheet);
            zip.finish();
            return output.toByteArray();
        }
    }

    private void put(ZipOutputStream zip, String name, String content) throws Exception {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private String inlineCell(String ref, String value) {
        return "<c r=\"" + ref + "\" t=\"inlineStr\"><is><t>" + value + "</t></is></c>";
    }

    private String columnName(int index) {
        int value = index + 1;
        StringBuilder result = new StringBuilder();
        while (value > 0) {
            int remainder = (value - 1) % 26;
            result.insert(0, (char) ('A' + remainder));
            value = (value - 1) / 26;
        }
        return result.toString();
    }
}
