package com.homeschool.platform.module.score.service;

import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.common.office.SpreadsheetSupport;
import com.homeschool.platform.module.assignment.vo.TeachingOptionVO;
import com.homeschool.platform.module.score.dto.ScoreBatchRequest;
import com.homeschool.platform.module.score.dto.ScoreRecordRequest;
import com.homeschool.platform.module.score.vo.ExamOptionVO;
import com.homeschool.platform.module.score.vo.ScoreEntryRowVO;
import com.homeschool.platform.module.score.vo.ScoreImportResultVO;
import com.homeschool.platform.module.score.vo.ScoreStatsVO;
import com.homeschool.platform.module.score.vo.ScoreWorkspaceOptionsVO;
import com.homeschool.platform.module.user.vo.ImportErrorVO;
import com.homeschool.platform.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class ScoreSheetService {

    private static final String[] TEMPLATE_HEADERS = {
            "学号", "姓名", "分数", "是否缺考", "备注"
    };

    private final ScoreService scoreService;

    public ScoreSheetService(ScoreService scoreService) {
        this.scoreService = scoreService;
    }

    public byte[] createTemplate(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        List<ScoreEntryRowVO> entries =
                scoreService.entryRows(examId, classId, subjectId, principal);
        List<List<String>> rows = new ArrayList<>();
        rows.add(List.of(TEMPLATE_HEADERS));
        for (ScoreEntryRowVO entry : entries) {
            rows.add(List.of(
                    entry.getStudentNo(),
                    entry.getStudentName(),
                    entry.getScore() == null ? "" : entry.getScore().toPlainString(),
                    Integer.valueOf(1).equals(entry.getIsAbsent()) ? "是" : "否",
                    entry.getRemark() == null ? "" : entry.getRemark()));
        }
        return SpreadsheetSupport.writeXlsx("成绩导入模板", rows, Set.of(2));
    }

    public ScoreImportResultVO importScores(
            Long examId,
            Long classId,
            Long subjectId,
            String changeReason,
            MultipartFile file,
            UserPrincipal principal) {
        List<ScoreEntryRowVO> roster =
                scoreService.entryRows(examId, classId, subjectId, principal);
        Map<String, ScoreEntryRowVO> rosterByNo = new HashMap<>();
        BigDecimal fullScore = BigDecimal.valueOf(100);
        for (ScoreEntryRowVO entry : roster) {
            rosterByNo.put(entry.getStudentNo(), entry);
        }
        TeachingOptionVO subject =
                subjectScope(examId, classId, subjectId, principal);
        if (subject != null) {
            fullScore = subject.fullScore();
        }
        List<List<String>> rows = SpreadsheetSupport.read(file);
        if (rows.size() < 2) {
            throw new BusinessException("导入文件没有可处理的数据行");
        }
        Map<String, Integer> headerIndex = headerIndex(rows.get(0));
        for (String required : List.of("学号", "分数", "是否缺考", "备注")) {
            if (!headerIndex.containsKey(required)) {
                throw new BusinessException("导入文件缺少必需列：" + required);
            }
        }

        List<ScoreRecordRequest> records = new ArrayList<>();
        List<ImportErrorVO> errors = new ArrayList<>();
        Set<String> seenStudentNos = new HashSet<>();
        int totalRows = 0;
        for (int rowIndex = 1; rowIndex < rows.size(); rowIndex++) {
            List<String> row = rows.get(rowIndex);
            if (row.stream().allMatch(value -> !StringUtils.hasText(value))) {
                continue;
            }
            totalRows++;
            int displayRow = rowIndex + 1;
            try {
                String studentNo = value(row, headerIndex, "学号");
                if (!StringUtils.hasText(studentNo)) {
                    throw new BusinessException("学号不能为空");
                }
                ScoreEntryRowVO rosterRow = rosterByNo.get(studentNo);
                if (rosterRow == null) {
                    throw new BusinessException("学号不属于当前班级：" + studentNo);
                }
                if (!seenStudentNos.add(studentNo)) {
                    throw new BusinessException("学号在文件中重复：" + studentNo);
                }
                boolean absent = parseAbsent(value(row, headerIndex, "是否缺考"));
                String scoreText = value(row, headerIndex, "分数");
                BigDecimal score = null;
                if (!absent) {
                    if (!StringUtils.hasText(scoreText)) {
                        throw new BusinessException("未缺考学生必须填写分数");
                    }
                    try {
                        score = new BigDecimal(scoreText);
                    } catch (NumberFormatException exception) {
                        throw new BusinessException("分数必须是数字");
                    }
                    if (score.compareTo(BigDecimal.ZERO) < 0
                            || score.compareTo(fullScore) > 0) {
                        throw new BusinessException(
                                "分数必须在 0 到 " + fullScore.toPlainString() + " 之间");
                    }
                } else if (StringUtils.hasText(scoreText)) {
                    throw new BusinessException("缺考学生不能填写分数");
                }
                String remark = optional(row, headerIndex, "备注");
                if (remark != null && remark.length() > 255) {
                    throw new BusinessException("备注不能超过 255 个字符");
                }
                records.add(new ScoreRecordRequest(
                        rosterRow.getStudentId(),
                        score,
                        absent,
                        remark));
            } catch (RuntimeException exception) {
                errors.add(new ImportErrorVO(
                        displayRow,
                        StringUtils.hasText(exception.getMessage())
                                ? exception.getMessage()
                                : "数据格式不正确"));
            }
        }
        if (totalRows == 0) {
            throw new BusinessException("导入文件没有可处理的数据行");
        }
        if (!errors.isEmpty()) {
            return new ScoreImportResultVO(
                    false,
                    totalRows,
                    0,
                    errors.size(),
                    errors,
                    "存在错误行，整批成绩均未写入，请修正后重新导入");
        }
        String reason = StringUtils.hasText(changeReason)
                ? changeReason.trim()
                : "Excel批量导入";
        if (reason.length() > 255) {
            reason = reason.substring(0, 255);
        }
        scoreService.batchSave(
                new ScoreBatchRequest(
                        examId,
                        classId,
                        subjectId,
                        reason,
                        records),
                principal);
        return new ScoreImportResultVO(
                true,
                totalRows,
                records.size(),
                0,
                List.of(),
                "成绩导入成功");
    }

    public byte[] exportScoreSheet(
            Long examId,
            Long classId,
            UserPrincipal principal) {
        ScoreWorkspaceOptionsVO workspace = scoreService.workspaceOptions(principal);
        ExamOptionVO exam = workspace.exams().stream()
                .filter(item -> item.id().equals(examId))
                .findFirst()
                .orElseThrow(() -> new BusinessException(404, "考试不存在或未发布"));
        Map<Long, TeachingOptionVO> subjectOptions = new LinkedHashMap<>();
        for (TeachingOptionVO option : workspace.teachings()) {
            if (option.classId().equals(classId)) {
                subjectOptions.putIfAbsent(option.subjectId(), option);
            }
        }
        if (subjectOptions.isEmpty()) {
            throw new BusinessException(403, "没有可导出的班级学科成绩");
        }

        List<TeachingOptionVO> subjects = new ArrayList<>(subjectOptions.values());
        Map<Long, List<ScoreEntryRowVO>> entriesBySubject = new LinkedHashMap<>();
        Map<Long, ScoreStatsVO> statsBySubject = new LinkedHashMap<>();
        for (TeachingOptionVO subject : subjects) {
            entriesBySubject.put(
                    subject.subjectId(),
                    scoreService.entryRows(
                            examId,
                            classId,
                            subject.subjectId(),
                            principal));
            statsBySubject.put(
                    subject.subjectId(),
                    scoreService.statistics(
                            examId,
                            classId,
                            subject.subjectId(),
                            principal));
        }

        List<ScoreEntryRowVO> roster = entriesBySubject.values().iterator().next();
        List<List<String>> rows = new ArrayList<>();
        List<String> header = new ArrayList<>();
        header.add("学号");
        header.add("姓名");
        for (TeachingOptionVO subject : subjects) {
            header.add(subject.subjectName());
        }
        header.add("总分");
        rows.add(header);

        Set<Integer> numericColumns = new LinkedHashSet<>();
        for (int i = 0; i < subjects.size(); i++) {
            numericColumns.add(i + 2);
        }
        numericColumns.add(subjects.size() + 2);

        for (ScoreEntryRowVO student : roster) {
            List<String> row = new ArrayList<>();
            row.add(student.getStudentNo());
            row.add(student.getStudentName());
            BigDecimal total = BigDecimal.ZERO;
            boolean hasScore = false;
            for (TeachingOptionVO subject : subjects) {
                ScoreEntryRowVO entry = entriesBySubject.get(subject.subjectId())
                        .stream()
                        .filter(item -> item.getStudentId().equals(student.getStudentId()))
                        .findFirst()
                        .orElse(null);
                if (entry == null) {
                    row.add("");
                } else if (Integer.valueOf(1).equals(entry.getIsAbsent())) {
                    row.add("缺考");
                } else if (entry.getScore() == null) {
                    row.add("");
                } else {
                    row.add(entry.getScore().toPlainString());
                    total = total.add(entry.getScore());
                    hasScore = true;
                }
            }
            row.add(hasScore ? total.toPlainString() : "");
            rows.add(row);
        }

        addStatRow(rows, "班级平均分", subjects, statsBySubject, "averageScore");
        addStatRow(rows, "最高分", subjects, statsBySubject, "highestScore");
        addStatRow(rows, "最低分", subjects, statsBySubject, "lowestScore");
        addStatRow(rows, "及格率", subjects, statsBySubject, "passRate");
        addStatRow(rows, "已录入人数", subjects, statsBySubject, "enteredCount");
        addStatRow(rows, "缺考人数", subjects, statsBySubject, "absentCount");
        return SpreadsheetSupport.writeXlsx(
                sanitizeSheetName(exam.name()),
                rows,
                numericColumns);
    }

    private void addStatRow(
            List<List<String>> rows,
            String label,
            List<TeachingOptionVO> subjects,
            Map<Long, ScoreStatsVO> statsBySubject,
            String field) {
        List<String> row = new ArrayList<>();
        row.add(label);
        row.add("");
        for (TeachingOptionVO subject : subjects) {
            ScoreStatsVO stats = statsBySubject.get(subject.subjectId());
            Object value = switch (field) {
                case "averageScore" -> stats.getAverageScore();
                case "highestScore" -> stats.getHighestScore();
                case "lowestScore" -> stats.getLowestScore();
                case "passRate" -> stats.getPassRate();
                case "enteredCount" -> stats.getEnteredCount();
                case "absentCount" -> stats.getAbsentCount();
                default -> null;
            };
            if (value == null) {
                row.add("");
            } else if ("passRate".equals(field)) {
                row.add(value + "%");
            } else if (value instanceof BigDecimal decimal) {
                row.add(decimal.toPlainString());
            } else {
                row.add(String.valueOf(value));
            }
        }
        row.add("");
        rows.add(row);
    }

    private TeachingOptionVO subjectScope(
            Long examId,
            Long classId,
            Long subjectId,
            UserPrincipal principal) {
        return scoreService.workspaceOptions(principal).teachings().stream()
                .filter(item -> item.classId().equals(classId)
                        && item.subjectId().equals(subjectId))
                .findFirst()
                .orElse(null);
    }

    private Map<String, Integer> headerIndex(List<String> header) {
        Map<String, Integer> result = new HashMap<>();
        for (int i = 0; i < header.size(); i++) {
            result.put(header.get(i).trim(), i);
        }
        return result;
    }

    private boolean parseAbsent(String value) {
        if (!StringUtils.hasText(value)) {
            return false;
        }
        String normalized = value.trim().toLowerCase();
        if (Set.of("是", "1", "true", "缺考").contains(normalized)) {
            return true;
        }
        if (Set.of("否", "0", "false", "正常").contains(normalized)) {
            return false;
        }
        throw new BusinessException("是否缺考只能填写“是”或“否”");
    }

    private String value(
            List<String> row,
            Map<String, Integer> headerIndex,
            String header) {
        return optional(row, headerIndex, header) == null
                ? ""
                : optional(row, headerIndex, header);
    }

    private String optional(
            List<String> row,
            Map<String, Integer> headerIndex,
            String header) {
        Integer index = headerIndex.get(header);
        if (index == null || index >= row.size()) {
            return null;
        }
        String value = row.get(index);
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private String sanitizeSheetName(String value) {
        String sanitized = value == null
                ? "班级成绩单"
                : value.replaceAll("[\\\\/*?:\\[\\]]", "_");
        return sanitized.length() > 31 ? sanitized.substring(0, 31) : sanitized;
    }
}
