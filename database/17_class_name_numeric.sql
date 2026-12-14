USE home_school_platform;

SET NAMES utf8mb4;

-- 将班级名称中的中文序号统一改为阿拉伯数字。
UPDATE school_class
SET class_name = CASE class_name
    WHEN '一班' THEN '1班'
    WHEN '二班' THEN '2班'
    WHEN '三班' THEN '3班'
    WHEN '四班' THEN '4班'
    WHEN '五班' THEN '5班'
    ELSE class_name
END
WHERE deleted = 0
  AND class_name IN ('一班', '二班', '三班', '四班', '五班');

-- 同步更新学生、家长姓名中使用的班级名称。
UPDATE sys_user
SET real_name = REPLACE(
    REPLACE(
        REPLACE(
            REPLACE(
                REPLACE(real_name, '一班', '1班'),
                '二班',
                '2班'
            ),
            '三班',
            '3班'
        ),
        '四班',
        '4班'
    ),
    '五班',
    '5班'
)
WHERE deleted = 0
  AND (
      real_name LIKE '%一班%'
      OR real_name LIKE '%二班%'
      OR real_name LIKE '%三班%'
      OR real_name LIKE '%四班%'
      OR real_name LIKE '%五班%'
  );
