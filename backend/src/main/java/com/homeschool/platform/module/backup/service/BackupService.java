package com.homeschool.platform.module.backup.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.homeschool.platform.common.api.PageResponse;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.backup.dto.BackupCreateRequest;
import com.homeschool.platform.module.backup.dto.BackupRestoreRequest;
import com.homeschool.platform.module.backup.entity.BackupRecord;
import com.homeschool.platform.module.backup.entity.BackupTableManifest;
import com.homeschool.platform.module.backup.mapper.BackupRecordMapper;
import com.homeschool.platform.module.backup.mapper.BackupTableManifestMapper;
import com.homeschool.platform.module.backup.vo.BackupDownloadVO;
import com.homeschool.platform.module.backup.vo.BackupRecordVO;
import com.homeschool.platform.module.backup.vo.BackupRestoreResultVO;
import com.homeschool.platform.module.backup.vo.BackupScheduleVO;
import com.homeschool.platform.security.UserPrincipal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.sql.DataSource;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.DigestInputStream;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Time;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;

@Service
public class BackupService {

    private static final int ARCHIVE_VERSION = 1;
    private static final DateTimeFormatter FILE_TIME =
            DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");
    private static final Set<String> EXCLUDED_TABLES = Set.of(
            "backup_record",
            "backup_table_manifest");

    private final DataSource dataSource;
    private final ObjectMapper objectMapper;
    private final BackupRecordMapper backupMapper;
    private final BackupTableManifestMapper manifestMapper;
    private final Path backupRoot;
    private final boolean scheduleEnabled;
    private final String dailyCron;
    private final String weeklyCron;
    private final ReentrantLock backupLock = new ReentrantLock();

    public BackupService(
            DataSource dataSource,
            ObjectMapper objectMapper,
            BackupRecordMapper backupMapper,
            BackupTableManifestMapper manifestMapper,
            @Value("${app.backup.root:./backups}") String backupRoot,
            @Value("${app.backup.enabled:true}") boolean scheduleEnabled,
            @Value("${app.backup.daily-incremental-cron:0 0 3 * * *}")
            String dailyCron,
            @Value("${app.backup.weekly-full-cron:0 15 3 * * SUN}")
            String weeklyCron) {
        this.dataSource = dataSource;
        this.objectMapper = objectMapper;
        this.backupMapper = backupMapper;
        this.manifestMapper = manifestMapper;
        this.backupRoot = Path.of(backupRoot).toAbsolutePath().normalize();
        this.scheduleEnabled = scheduleEnabled;
        this.dailyCron = dailyCron;
        this.weeklyCron = weeklyCron;
    }

    public BackupScheduleVO schedule() {
        return new BackupScheduleVO(
                scheduleEnabled,
                dailyCron,
                weeklyCron,
                backupRoot.toString(),
                listBusinessTables().size());
    }

    public PageResponse<BackupRecordVO> page(long page, long size) {
        Page<BackupRecord> result = backupMapper.selectPage(
                new Page<>(
                        Math.max(1, page),
                        Math.min(100, Math.max(1, size))),
                Wrappers.<BackupRecord>lambdaQuery()
                        .orderByDesc(BackupRecord::getCreatedAt)
                        .orderByDesc(BackupRecord::getId));
        return new PageResponse<>(
                result.getRecords().stream().map(this::toVO).toList(),
                result.getTotal(),
                page,
                size);
    }

    public BackupRecordVO createManual(
            BackupCreateRequest request,
            UserPrincipal principal) {
        String type = StringUtils.hasText(request.backupType())
                ? request.backupType()
                : "FULL";
        BackupRecord record = createBackup(
                type,
                "MANUAL",
                principal.getUserId(),
                request.note());
        return toVO(record);
    }

    public BackupRecordVO createScheduled(
            String requestedType,
            String triggerType) {
        BackupRecord record = createBackup(
                requestedType,
                triggerType,
                null,
                "自动计划任务");
        return toVO(record);
    }

    public BackupDownloadVO download(Long backupId) {
        BackupRecord record = requireBackup(backupId);
        if (!"SUCCESS".equals(record.getStatus())) {
            throw new BusinessException(409, "只有成功的备份文件可以下载");
        }
        Path file = resolveBackupFile(record.getFileName());
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(404, "备份文件不存在");
        }
        return new BackupDownloadVO(
                record.getFileName(),
                record.getFileSize() == null ? 0 : record.getFileSize(),
                new FileSystemResource(file));
    }

    public BackupRestoreResultVO restore(
            Long backupId,
            BackupRestoreRequest request,
            UserPrincipal principal) {
        if (!"RESTORE".equals(request.confirmationText().trim())) {
            throw new BusinessException("请输入 RESTORE 确认恢复操作");
        }
        BackupRecord target = requireBackup(backupId);
        if (!"SUCCESS".equals(target.getStatus())) {
            throw new BusinessException(409, "只能恢复成功的备份");
        }
        List<BackupRecord> chain = restoreChain(target);
        List<BackupArchive> archives = new ArrayList<>();
        for (BackupRecord item : chain) {
            verifyFile(item);
            archives.add(readArchive(item));
        }
        if (!backupLock.tryLock()) {
            throw new BusinessException(409, "已有备份或恢复任务正在执行");
        }
        try {
            BackupRecord safety = doCreateBackup(
                    "FULL",
                    "PRE_RESTORE",
                    principal.getUserId(),
                    "恢复前自动安全备份");
            ApplySummary summary = applyArchives(archives);
            return new BackupRestoreResultVO(
                    target.getId(),
                    safety.getId(),
                    chain.stream().map(BackupRecord::getId).toList(),
                    summary.tableCount(),
                    summary.rowCount(),
                    "数据恢复成功，恢复前的数据已保存为安全备份 #" + safety.getId());
        } finally {
            backupLock.unlock();
        }
    }

    private BackupRecord createBackup(
            String requestedType,
            String triggerType,
            Long createdBy,
            String note) {
        if (!backupLock.tryLock()) {
            throw new BusinessException(409, "已有备份或恢复任务正在执行");
        }
        try {
            return doCreateBackup(
                    requestedType,
                    triggerType,
                    createdBy,
                    note);
        } finally {
            backupLock.unlock();
        }
    }

    private BackupRecord doCreateBackup(
            String requestedType,
            String triggerType,
            Long createdBy,
            String note) {
        BackupRecord previous = backupMapper.selectOne(
                Wrappers.<BackupRecord>lambdaQuery()
                        .eq(BackupRecord::getStatus, "SUCCESS")
                        .orderByDesc(BackupRecord::getCompletedAt)
                        .orderByDesc(BackupRecord::getId)
                        .last("LIMIT 1"));
        String backupType = "INCREMENTAL".equals(requestedType) && previous != null
                ? "INCREMENTAL"
                : "FULL";
        String fileName = LocalDateTime.now().format(FILE_TIME)
                + "-" + backupType.toLowerCase()
                + "-" + UUID.randomUUID().toString().substring(0, 8)
                + ".json.gz";
        BackupRecord record = new BackupRecord();
        record.setBackupName(("FULL".equals(backupType) ? "全量备份" : "增量备份")
                + " · " + LocalDateTime.now().format(
                        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        record.setFileName(fileName);
        record.setBackupType(backupType);
        record.setTriggerType(triggerType);
        record.setStatus("RUNNING");
        record.setBaseBackupId("INCREMENTAL".equals(backupType)
                ? previous.getId()
                : null);
        record.setTableCount(0);
        record.setIncludedTableCount(0);
        record.setTotalRows(0L);
        record.setFileSize(0L);
        record.setNote(StringUtils.hasText(note) ? note.trim() : null);
        record.setCreatedBy(createdBy);
        record.setCreatedAt(LocalDateTime.now());
        backupMapper.insert(record);

        Path targetFile = resolveBackupFile(fileName);
        try {
            Files.createDirectories(backupRoot);
            Map<String, String> previousHashes = previous == null
                    ? Map.of()
                    : manifestMapper.selectList(
                                    Wrappers.<BackupTableManifest>lambdaQuery()
                                            .eq(BackupTableManifest::getBackupId,
                                                    previous.getId()))
                            .stream()
                            .collect(java.util.stream.Collectors.toMap(
                                    BackupTableManifest::getTableName,
                                    BackupTableManifest::getContentHash,
                                    (left, right) -> left,
                                    LinkedHashMap::new));
            List<TableSnapshot> allSnapshots = snapshotTables();
            List<TableSnapshot> included = new ArrayList<>();
            for (TableSnapshot snapshot : allSnapshots) {
                boolean changed = "FULL".equals(backupType)
                        || !Objects.equals(
                                previousHashes.get(snapshot.tableName()),
                                snapshot.contentHash());
                if (changed) {
                    included.add(snapshot);
                }
            }
            BackupArchive archive = new BackupArchive(
                    ARCHIVE_VERSION,
                    record.getId(),
                    backupType,
                    LocalDateTime.now().toString(),
                    included);
            writeArchive(targetFile, archive);
            long fileSize = Files.size(targetFile);
            String checksum = sha256(targetFile);
            record.setTableCount(allSnapshots.size());
            record.setIncludedTableCount(included.size());
            record.setTotalRows(included.stream()
                    .mapToLong(TableSnapshot::rowCount)
                    .sum());
            record.setFileSize(fileSize);
            record.setChecksumSha256(checksum);
            record.setStatus("SUCCESS");
            record.setCompletedAt(LocalDateTime.now());
            backupMapper.updateById(record);

            Set<String> includedNames = new HashSet<>();
            included.forEach(item -> includedNames.add(item.tableName()));
            for (TableSnapshot snapshot : allSnapshots) {
                BackupTableManifest manifest = new BackupTableManifest();
                manifest.setBackupId(record.getId());
                manifest.setTableName(snapshot.tableName());
                manifest.setRowCount(snapshot.rowCount());
                manifest.setContentHash(snapshot.contentHash());
                manifest.setIncluded(includedNames.contains(snapshot.tableName()) ? 1 : 0);
                manifest.setCreatedAt(LocalDateTime.now());
                manifestMapper.insert(manifest);
            }
            return record;
        } catch (Exception exception) {
            try {
                Files.deleteIfExists(targetFile);
            } catch (IOException ignored) {
                // Keep the original backup failure.
            }
            record.setStatus("FAILED");
            record.setCompletedAt(LocalDateTime.now());
            record.setErrorMessage(truncate(
                    StringUtils.hasText(exception.getMessage())
                            ? exception.getMessage()
                            : exception.getClass().getSimpleName(),
                    1000));
            backupMapper.updateById(record);
            throw new BusinessException(500, "备份失败：" + record.getErrorMessage());
        }
    }

    private List<TableSnapshot> snapshotTables() {
        List<String> tableNames = listBusinessTables();
        List<TableSnapshot> snapshots = new ArrayList<>();
        try (Connection connection = dataSource.getConnection()) {
            for (String tableName : tableNames) {
                snapshots.add(snapshotTable(connection, tableName));
            }
            return snapshots;
        } catch (SQLException | IOException exception) {
            throw new BusinessException(500, "读取数据库快照失败：" + exception.getMessage());
        }
    }

    private TableSnapshot snapshotTable(Connection connection, String tableName)
            throws SQLException, IOException {
        String quotedTable = quoteIdentifier(tableName);
        String createSql;
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SHOW CREATE TABLE " + quotedTable)) {
            if (!result.next()) {
                throw new SQLException("无法读取表结构：" + tableName);
            }
            createSql = result.getString(2);
        }

        List<ColumnSnapshot> columns = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT * FROM " + quotedTable + " WHERE 1 = 0")) {
            ResultSetMetaData metadata = result.getMetaData();
            for (int index = 1; index <= metadata.getColumnCount(); index++) {
                columns.add(new ColumnSnapshot(
                        metadata.getColumnName(index),
                        metadata.getColumnType(index)));
            }
        }

        List<String> orderColumns = primaryKeyColumns(connection, tableName);
        String orderBy = orderColumns.isEmpty()
                ? ""
                : " ORDER BY " + orderColumns.stream()
                        .map(this::quoteIdentifier)
                        .collect(java.util.stream.Collectors.joining(", "));
        List<List<CellSnapshot>> rows = new ArrayList<>();
        try (Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery(
                     "SELECT * FROM " + quotedTable + orderBy)) {
            while (result.next()) {
                List<CellSnapshot> row = new ArrayList<>(columns.size());
                for (int index = 1; index <= columns.size(); index++) {
                    row.add(encodeCell(result.getObject(index)));
                }
                rows.add(row);
            }
        }
        HashPayload payload = new HashPayload(createSql, columns, rows);
        String hash = HexFormat.of().formatHex(
                Sha256.digest(objectMapper.writeValueAsBytes(payload)));
        return new TableSnapshot(
                tableName,
                createSql,
                columns,
                rows,
                rows.size(),
                hash);
    }

    private List<String> primaryKeyColumns(Connection connection, String tableName)
            throws SQLException {
        Map<Short, String> keyColumns = new java.util.TreeMap<>();
        DatabaseMetaData metadata = connection.getMetaData();
        try (ResultSet keys = metadata.getPrimaryKeys(
                connection.getCatalog(),
                null,
                tableName)) {
            while (keys.next()) {
                keyColumns.put(
                        keys.getShort("KEY_SEQ"),
                        keys.getString("COLUMN_NAME"));
            }
        }
        return new ArrayList<>(keyColumns.values());
    }

    private List<String> listBusinessTables() {
        List<String> result = new ArrayList<>();
        try (Connection connection = dataSource.getConnection();
             Statement statement = connection.createStatement();
             ResultSet tables = statement.executeQuery(
                     "SHOW FULL TABLES WHERE Table_type = 'BASE TABLE'")) {
            while (tables.next()) {
                String name = tables.getString(1);
                if (!EXCLUDED_TABLES.contains(name)) {
                    result.add(name);
                }
            }
        } catch (SQLException exception) {
            throw new BusinessException(500, "无法读取数据库表清单：" + exception.getMessage());
        }
        result.sort(Comparator.naturalOrder());
        return result;
    }

    private void writeArchive(Path target, BackupArchive archive) throws IOException {
        try (OutputStream fileOutput = Files.newOutputStream(target);
             GZIPOutputStream gzip = new GZIPOutputStream(fileOutput)) {
            objectMapper.writeValue(gzip, archive);
        }
    }

    private BackupArchive readArchive(BackupRecord record) {
        Path file = resolveBackupFile(record.getFileName());
        try (InputStream input = Files.newInputStream(file);
             GZIPInputStream gzip = new GZIPInputStream(input)) {
            BackupArchive archive = objectMapper.readValue(gzip, BackupArchive.class);
            if (archive.formatVersion() != ARCHIVE_VERSION
                    || !record.getId().equals(archive.backupId())
                    || !record.getBackupType().equals(archive.backupType())) {
                throw new BusinessException(409, "备份文件元数据校验失败");
            }
            return archive;
        } catch (IOException exception) {
            throw new BusinessException(409, "备份文件损坏或无法读取");
        }
    }

    private List<BackupRecord> restoreChain(BackupRecord target) {
        List<BackupRecord> chain = new ArrayList<>();
        BackupRecord current = target;
        Set<Long> visited = new HashSet<>();
        int guard = 0;
        while (current != null) {
            if (!visited.add(current.getId()) || guard++ > 100) {
                throw new BusinessException(409, "增量备份链存在循环或层级过深");
            }
            chain.add(current);
            if ("FULL".equals(current.getBackupType())) {
                break;
            }
            if (current.getBaseBackupId() == null) {
                throw new BusinessException(409, "增量备份缺少基础备份");
            }
            current = requireBackup(current.getBaseBackupId());
            if (!"SUCCESS".equals(current.getStatus())) {
                throw new BusinessException(409, "备份链中存在未成功的备份");
            }
        }
        if (chain.isEmpty() || !"FULL".equals(chain.get(chain.size() - 1).getBackupType())) {
            throw new BusinessException(409, "无法找到完整的基础全量备份");
        }
        List<BackupRecord> ordered = new ArrayList<>(chain);
        java.util.Collections.reverse(ordered);
        return ordered;
    }

    private ApplySummary applyArchives(List<BackupArchive> archives) {
        int restoredTables = 0;
        long restoredRows = 0;
        try (Connection connection = dataSource.getConnection()) {
            boolean oldAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try (Statement statement = connection.createStatement()) {
                statement.execute("SET FOREIGN_KEY_CHECKS = 0");
                Set<String> existingTables = existingTables(connection);
                for (BackupArchive archive : archives) {
                    for (TableSnapshot snapshot : archive.tables()) {
                        if (!existingTables.contains(snapshot.tableName())) {
                            statement.execute(snapshot.createSql());
                            existingTables.add(snapshot.tableName());
                        }
                        String quotedTable = quoteIdentifier(snapshot.tableName());
                        statement.executeUpdate("DELETE FROM " + quotedTable);
                        if (!snapshot.rows().isEmpty()) {
                            insertRows(connection, snapshot);
                        }
                        restoredTables++;
                        restoredRows += snapshot.rows().size();
                    }
                }
                connection.commit();
                statement.execute("SET FOREIGN_KEY_CHECKS = 1");
            } catch (Exception exception) {
                try {
                    connection.rollback();
                } catch (SQLException ignored) {
                    // Preserve original restore failure.
                }
                try (Statement statement = connection.createStatement()) {
                    statement.execute("SET FOREIGN_KEY_CHECKS = 1");
                } catch (SQLException ignored) {
                    // The connection will be discarded after the failure.
                }
                throw new BusinessException(
                        500,
                        "恢复失败，可使用恢复前自动生成的安全备份还原："
                                + exception.getMessage());
            } finally {
                connection.setAutoCommit(oldAutoCommit);
            }
            return new ApplySummary(restoredTables, restoredRows);
        } catch (SQLException exception) {
            throw new BusinessException(500, "恢复数据库连接失败：" + exception.getMessage());
        }
    }

    private void insertRows(Connection connection, TableSnapshot snapshot)
            throws SQLException {
        String columnSql = snapshot.columns().stream()
                .map(ColumnSnapshot::name)
                .map(this::quoteIdentifier)
                .collect(java.util.stream.Collectors.joining(", "));
        String parameterSql = snapshot.columns().stream()
                .map(column -> "?")
                .collect(java.util.stream.Collectors.joining(", "));
        String sql = "INSERT INTO " + quoteIdentifier(snapshot.tableName())
                + " (" + columnSql + ") VALUES (" + parameterSql + ")";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            int batchSize = 0;
            for (List<CellSnapshot> row : snapshot.rows()) {
                for (int index = 0; index < snapshot.columns().size(); index++) {
                    bindCell(
                            statement,
                            index + 1,
                            snapshot.columns().get(index),
                            row.get(index));
                }
                statement.addBatch();
                if (++batchSize >= 500) {
                    statement.executeBatch();
                    batchSize = 0;
                }
            }
            if (batchSize > 0) {
                statement.executeBatch();
            }
        }
    }

    private void bindCell(
            PreparedStatement statement,
            int index,
            ColumnSnapshot column,
            CellSnapshot cell) throws SQLException {
        if ("null".equals(cell.type())) {
            statement.setNull(index, column.jdbcType());
            return;
        }
        switch (cell.type()) {
            case "binary" -> statement.setBytes(
                    index,
                    Base64.getDecoder().decode(cell.value()));
            case "boolean" -> statement.setBoolean(
                    index,
                    Boolean.parseBoolean(cell.value()));
            case "number" -> statement.setBigDecimal(
                    index,
                    new BigDecimal(cell.value()));
            case "date" -> statement.setDate(
                    index,
                    Date.valueOf(LocalDate.parse(cell.value())));
            case "time" -> statement.setTime(
                    index,
                    Time.valueOf(LocalTime.parse(cell.value())));
            case "timestamp" -> statement.setTimestamp(
                    index,
                    Timestamp.valueOf(LocalDateTime.parse(cell.value())));
            default -> statement.setString(index, cell.value());
        }
    }

    private Set<String> existingTables(Connection connection) throws SQLException {
        Set<String> result = new HashSet<>();
        try (Statement statement = connection.createStatement();
             ResultSet tables = statement.executeQuery(
                     "SHOW FULL TABLES WHERE Table_type = 'BASE TABLE'")) {
            while (tables.next()) {
                result.add(tables.getString(1));
            }
        }
        return result;
    }

    private CellSnapshot encodeCell(Object value) {
        if (value == null) {
            return new CellSnapshot("null", null);
        }
        if (value instanceof byte[] bytes) {
            return new CellSnapshot("binary", Base64.getEncoder().encodeToString(bytes));
        }
        if (value instanceof Boolean booleanValue) {
            return new CellSnapshot("boolean", booleanValue.toString());
        }
        if (value instanceof Number number) {
            return new CellSnapshot("number", number.toString());
        }
        if (value instanceof Timestamp timestamp) {
            return new CellSnapshot("timestamp", timestamp.toLocalDateTime().toString());
        }
        if (value instanceof LocalDateTime dateTime) {
            return new CellSnapshot("timestamp", dateTime.toString());
        }
        if (value instanceof Date date) {
            return new CellSnapshot("date", date.toLocalDate().toString());
        }
        if (value instanceof LocalDate date) {
            return new CellSnapshot("date", date.toString());
        }
        if (value instanceof Time time) {
            return new CellSnapshot("time", time.toLocalTime().toString());
        }
        if (value instanceof LocalTime time) {
            return new CellSnapshot("time", time.toString());
        }
        return new CellSnapshot("string", String.valueOf(value));
    }

    private void verifyFile(BackupRecord record) {
        Path file = resolveBackupFile(record.getFileName());
        if (!Files.isRegularFile(file)) {
            throw new BusinessException(409, "备份链中的文件不存在：" + record.getFileName());
        }
        try {
            if (!sha256(file).equals(record.getChecksumSha256())) {
                throw new BusinessException(409, "备份文件校验失败：" + record.getFileName());
            }
        } catch (IOException exception) {
            throw new BusinessException(409, "无法校验备份文件：" + record.getFileName());
        }
    }

    private String sha256(Path file) throws IOException {
        MessageDigest digest = Sha256.newDigest();
        try (InputStream input = new DigestInputStream(
                Files.newInputStream(file),
                digest)) {
            input.transferTo(OutputStream.nullOutputStream());
        }
        return HexFormat.of().formatHex(digest.digest());
    }

    private Path resolveBackupFile(String fileName) {
        if (!StringUtils.hasText(fileName)
                || fileName.contains("/")
                || fileName.contains("\\")
                || fileName.contains("..")) {
            throw new BusinessException("备份文件名不安全");
        }
        Path resolved = backupRoot.resolve(fileName).normalize();
        if (!resolved.startsWith(backupRoot)) {
            throw new BusinessException("备份文件路径越界");
        }
        return resolved;
    }

    private BackupRecord requireBackup(Long id) {
        BackupRecord record = backupMapper.selectById(id);
        if (record == null) {
            throw new BusinessException(404, "备份记录不存在");
        }
        return record;
    }

    private BackupRecordVO toVO(BackupRecord record) {
        return new BackupRecordVO(
                record.getId(),
                record.getBackupName(),
                record.getFileName(),
                record.getBackupType(),
                record.getTriggerType(),
                record.getStatus(),
                record.getBaseBackupId(),
                record.getTableCount(),
                record.getIncludedTableCount(),
                record.getTotalRows(),
                record.getFileSize(),
                record.getChecksumSha256(),
                record.getNote(),
                record.getErrorMessage(),
                record.getCreatedBy(),
                record.getCreatedAt(),
                record.getCompletedAt());
    }

    private String quoteIdentifier(String identifier) {
        return "`" + identifier.replace("`", "``") + "`";
    }

    private String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength
                ? value
                : value.substring(0, maxLength);
    }

    private static final class Sha256 {
        private Sha256() {
        }

        static MessageDigest newDigest() {
            try {
                return MessageDigest.getInstance("SHA-256");
            } catch (Exception exception) {
                throw new IllegalStateException("SHA-256 unavailable", exception);
            }
        }

        static byte[] digest(byte[] value) {
            return newDigest().digest(value);
        }
    }

    private record BackupArchive(
            int formatVersion,
            Long backupId,
            String backupType,
            String createdAt,
            List<TableSnapshot> tables) {
    }

    private record TableSnapshot(
            String tableName,
            String createSql,
            List<ColumnSnapshot> columns,
            List<List<CellSnapshot>> rows,
            long rowCount,
            String contentHash) {
    }

    private record HashPayload(
            String createSql,
            List<ColumnSnapshot> columns,
            List<List<CellSnapshot>> rows) {
    }

    private record ColumnSnapshot(String name, int jdbcType) {
    }

    private record CellSnapshot(String type, String value) {
    }

    private record ApplySummary(int tableCount, long rowCount) {
    }
}
