package com.homeschool.platform.module.user.service;

import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.user.dto.CreateUserRequest;
import com.homeschool.platform.module.user.vo.ImportErrorVO;
import com.homeschool.platform.module.user.vo.UserImportResultVO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

@Service
public class UserImportService {

    public static final String[] HEADERS = {
            "登录账号", "初始密码", "姓名", "角色编码", "手机号", "邮箱",
            "工号/学号", "性别", "职称", "专业方向", "入职日期", "出生日期",
            "入学日期", "职业", "紧急联系电话"
    };

    private final UserAdminService userAdminService;
    private final Validator validator;

    public UserImportService(
            UserAdminService userAdminService,
            Validator validator) {
        this.userAdminService = userAdminService;
        this.validator = validator;
    }

    public byte[] createTemplate() {
        StringBuilder rows = new StringBuilder();
        rows.append("<row r=\"1\">");
        for (int i = 0; i < HEADERS.length; i++) {
            rows.append(inlineCell(columnName(i) + "1", HEADERS[i]));
        }
        rows.append("</row>");
        String sheet = "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>"
                + "<worksheet xmlns=\"http://schemas.openxmlformats.org/spreadsheetml/2006/main\">"
                + "<sheetData>" + rows + "</sheetData></worksheet>";
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             ZipOutputStream zip = new ZipOutputStream(output, StandardCharsets.UTF_8)) {
            putEntry(zip, "[Content_Types].xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                      <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                      <Default Extension="xml" ContentType="application/xml"/>
                      <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                      <Override PartName="/xl/worksheets/sheet1.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>
                    </Types>
                    """);
            putEntry(zip, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>
                    """);
            putEntry(zip, "xl/workbook.xml", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main"
                              xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
                      <sheets><sheet name="用户导入" sheetId="1" r:id="rId1"/></sheets>
                    </workbook>
                    """);
            putEntry(zip, "xl/_rels/workbook.xml.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                      <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet1.xml"/>
                    </Relationships>
                    """);
            putEntry(zip, "xl/worksheets/sheet1.xml", sheet);
            zip.finish();
            return output.toByteArray();
        } catch (IOException exception) {
            throw new IllegalStateException("无法生成用户导入模板", exception);
        }
    }

    public UserImportResultVO importFile(MultipartFile file, Long operatorId) {
        if (file == null || file.isEmpty()) {
            throw new BusinessException("请选择要导入的文件");
        }
        if (file.getSize() > 5L * 1024 * 1024) {
            throw new BusinessException("导入文件不能超过 5MB");
        }
        String filename = file.getOriginalFilename() == null
                ? ""
                : file.getOriginalFilename().toLowerCase();
        List<List<String>> sheetRows;
        try {
            byte[] bytes = file.getBytes();
            if (filename.endsWith(".csv")) {
                sheetRows = parseCsv(new String(bytes, StandardCharsets.UTF_8));
            } else if (filename.endsWith(".xlsx")) {
                sheetRows = parseXlsx(bytes);
            } else {
                throw new BusinessException("仅支持 .xlsx 或 .csv 文件");
            }
        } catch (IOException exception) {
            throw new BusinessException("读取导入文件失败");
        }
        if (sheetRows.size() < 2) {
            throw new BusinessException("导入文件没有可处理的数据行");
        }
        Map<String, Integer> headerIndex = new HashMap<>();
        List<String> headerRow = sheetRows.get(0);
        for (int i = 0; i < headerRow.size(); i++) {
            headerIndex.put(headerRow.get(i).trim(), i);
        }
        for (String required : List.of("登录账号", "初始密码", "姓名", "角色编码")) {
            if (!headerIndex.containsKey(required)) {
                throw new BusinessException("导入文件缺少必需列：" + required);
            }
        }
        if (sheetRows.size() - 1 > 1000) {
            throw new BusinessException("单次最多导入 1000 个用户");
        }

        int total = 0;
        int success = 0;
        List<ImportErrorVO> errors = new ArrayList<>();
        for (int rowIndex = 1; rowIndex < sheetRows.size(); rowIndex++) {
            List<String> row = sheetRows.get(rowIndex);
            if (row.stream().allMatch(value -> !StringUtils.hasText(value))) {
                continue;
            }
            total++;
            int displayRow = rowIndex + 1;
            try {
                CreateUserRequest request = toCreateRequest(row, headerIndex);
                Set<ConstraintViolation<CreateUserRequest>> violations =
                        validator.validate(request);
                if (!violations.isEmpty()) {
                    String message = violations.stream()
                            .map(ConstraintViolation::getMessage)
                            .distinct()
                            .reduce((left, right) -> left + "；" + right)
                            .orElse("字段校验失败");
                    throw new BusinessException(message);
                }
                userAdminService.create(request, operatorId);
                success++;
            } catch (RuntimeException exception) {
                String message = StringUtils.hasText(exception.getMessage())
                        ? exception.getMessage()
                        : "导入失败";
                errors.add(new ImportErrorVO(displayRow, message));
            }
        }
        return new UserImportResultVO(total, success, total - success, errors);
    }

    private CreateUserRequest toCreateRequest(
            List<String> row,
            Map<String, Integer> headerIndex) {
        String roleCode = value(row, headerIndex, "角色编码").toUpperCase();
        String gender = value(row, headerIndex, "性别");
        if ("男".equals(gender)) {
            gender = "MALE";
        } else if ("女".equals(gender)) {
            gender = "FEMALE";
        }
        return new CreateUserRequest(
                value(row, headerIndex, "登录账号"),
                value(row, headerIndex, "初始密码"),
                value(row, headerIndex, "姓名"),
                optional(row, headerIndex, "手机号"),
                optional(row, headerIndex, "邮箱"),
                roleCode,
                optional(row, headerIndex, "工号/学号"),
                optionalText(gender),
                optional(row, headerIndex, "职称"),
                optional(row, headerIndex, "专业方向"),
                parseDate(optional(row, headerIndex, "入职日期"), "入职日期"),
                parseDate(optional(row, headerIndex, "出生日期"), "出生日期"),
                parseDate(optional(row, headerIndex, "入学日期"), "入学日期"),
                optional(row, headerIndex, "职业"),
                optional(row, headerIndex, "紧急联系电话"));
    }

    private String value(List<String> row, Map<String, Integer> headerIndex, String header) {
        Integer index = headerIndex.get(header);
        if (index == null || index >= row.size()) {
            return "";
        }
        return row.get(index).trim();
    }

    private String optional(List<String> row, Map<String, Integer> headerIndex, String header) {
        return optionalText(value(row, headerIndex, header));
    }

    private String optionalText(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private LocalDate parseDate(String value, String label) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException exception) {
            throw new BusinessException(label + "格式应为 yyyy-MM-dd");
        }
    }

    private List<List<String>> parseCsv(String content) {
        String text = content.startsWith("\uFEFF") ? content.substring(1) : content;
        List<List<String>> rows = new ArrayList<>();
        List<String> row = new ArrayList<>();
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < text.length() && text.charAt(i + 1) == '"') {
                    cell.append('"');
                    i++;
                } else if (ch == '"') {
                    quoted = false;
                } else {
                    cell.append(ch);
                }
            } else if (ch == '"') {
                quoted = true;
            } else if (ch == ',') {
                row.add(cell.toString());
                cell.setLength(0);
            } else if (ch == '\n' || ch == '\r') {
                if (ch == '\r' && i + 1 < text.length() && text.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(cell.toString());
                cell.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
            } else {
                cell.append(ch);
            }
        }
        if (cell.length() > 0 || !row.isEmpty()) {
            row.add(cell.toString());
            rows.add(row);
        }
        return rows;
    }

    private List<List<String>> parseXlsx(byte[] bytes) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zip =
                     new ZipInputStream(new ByteArrayInputStream(bytes), StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                if (!entry.isDirectory()) {
                    entries.put(entry.getName(), zip.readAllBytes());
                }
            }
        }
        byte[] sheetBytes = entries.get("xl/worksheets/sheet1.xml");
        if (sheetBytes == null) {
            String workbookPath = findFirstWorksheetPath(entries);
            sheetBytes = entries.get(workbookPath);
        }
        if (sheetBytes == null) {
            throw new BusinessException("未找到可读取的工作表");
        }
        List<String> sharedStrings = entries.containsKey("xl/sharedStrings.xml")
                ? parseSharedStrings(entries.get("xl/sharedStrings.xml"))
                : List.of();
        Document sheet = parseXml(sheetBytes);
        NodeList rows = sheet.getElementsByTagName("row");
        List<List<String>> result = new ArrayList<>();
        for (int i = 0; i < rows.getLength(); i++) {
            Element row = (Element) rows.item(i);
            NodeList cells = row.getElementsByTagName("c");
            List<String> values = new ArrayList<>();
            for (int j = 0; j < cells.getLength(); j++) {
                Element cell = (Element) cells.item(j);
                int column = columnIndex(cell.getAttribute("r"));
                while (values.size() <= column) {
                    values.add("");
                }
                values.set(column, cellValue(cell, sharedStrings));
            }
            result.add(values);
        }
        return result;
    }

    private String findFirstWorksheetPath(Map<String, byte[]> entries) throws IOException {
        byte[] workbookBytes = entries.get("xl/workbook.xml");
        byte[] relsBytes = entries.get("xl/_rels/workbook.xml.rels");
        if (workbookBytes == null || relsBytes == null) {
            return null;
        }
        Document workbook = parseXml(workbookBytes);
        NodeList sheets = workbook.getElementsByTagName("sheet");
        if (sheets.getLength() == 0) {
            return null;
        }
        String relationId = ((Element) sheets.item(0))
                .getAttribute("r:id");
        Document rels = parseXml(relsBytes);
        NodeList relationships = rels.getElementsByTagName("Relationship");
        for (int i = 0; i < relationships.getLength(); i++) {
            Element relationship = (Element) relationships.item(i);
            if (relationId.equals(relationship.getAttribute("Id"))) {
                String target = relationship.getAttribute("Target");
                return target.startsWith("/") ? target.substring(1) : "xl/" + target;
            }
        }
        return null;
    }

    private List<String> parseSharedStrings(byte[] bytes) throws IOException {
        Document document = parseXml(bytes);
        NodeList items = document.getElementsByTagName("si");
        List<String> result = new ArrayList<>();
        for (int i = 0; i < items.getLength(); i++) {
            NodeList texts = ((Element) items.item(i)).getElementsByTagName("t");
            StringBuilder value = new StringBuilder();
            for (int j = 0; j < texts.getLength(); j++) {
                value.append(texts.item(j).getTextContent());
            }
            result.add(value.toString());
        }
        return result;
    }

    private String cellValue(Element cell, List<String> sharedStrings) {
        String type = cell.getAttribute("t");
        if ("inlineStr".equals(type)) {
            NodeList texts = cell.getElementsByTagName("t");
            StringBuilder value = new StringBuilder();
            for (int i = 0; i < texts.getLength(); i++) {
                value.append(texts.item(i).getTextContent());
            }
            return value.toString();
        }
        NodeList values = cell.getElementsByTagName("v");
        if (values.getLength() == 0) {
            return "";
        }
        String value = values.item(0).getTextContent();
        if ("s".equals(type)) {
            try {
                int index = Integer.parseInt(value);
                return index >= 0 && index < sharedStrings.size()
                        ? sharedStrings.get(index)
                        : "";
            } catch (NumberFormatException ignored) {
                return "";
            }
        }
        return value;
    }

    private int columnIndex(String reference) {
        int result = 0;
        for (int i = 0; i < reference.length(); i++) {
            char ch = reference.charAt(i);
            if (ch < 'A' || ch > 'Z') {
                break;
            }
            result = result * 26 + (ch - 'A' + 1);
        }
        return Math.max(0, result - 1);
    }

    private Document parseXml(byte[] bytes) throws IOException {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(new ByteArrayInputStream(bytes));
        } catch (Exception exception) {
            throw new IOException("XML解析失败", exception);
        }
    }

    private String inlineCell(String ref, String value) {
        return "<c r=\"" + ref + "\" t=\"inlineStr\"><is><t>"
                + xmlEscape(value) + "</t></is></c>";
    }

    private String xmlEscape(String value) {
        return value.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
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

    private void putEntry(ZipOutputStream zip, String name, String content) throws IOException {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(content.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
