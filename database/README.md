# 数据库脚本

当前阶段已完成基础组织与身份表，后续业务模块的脚本按模块追加。

| 文件 | 用途 |
|---|---|
| `00_create_database.sql` | 创建数据库 |
| `01_foundation_schema.sql` | 身份、组织、人员与关系表 |
| `02_foundation_data.sql` | 四种角色测试账号及基础关联数据 |
| `03_notice_schema.sql` | 通知、通知阅读和附件表 |
| `04_notice_data.sql` | 全校通知和班级通知测试数据 |
| `05_assignment_schema.sql` | 作业、作业提交和批改表 |
| `06_assignment_data.sql` | 已发布作业测试数据 |
| `07_score_schema.sql` | 考试与成绩表 |
| `08_score_data.sql` | 期中考试和三科成绩测试数据 |
| `09_leave_schema.sql` | 请假申请表 |
| `10_leave_data.sql` | 待审批请假测试数据 |
| `11_growth_schema.sql` | 学生成长档案表 |
| `12_growth_data.sql` | 学习表现和德育表现测试数据 |
| `13_interaction_schema.sql` | 家校留言会话和回复表 |
| `14_interaction_data.sql` | 家长留言和教师回复测试数据 |
| `15_operation_log_schema.sql` | 操作日志表 |
| `16_statistics_demo_data.sql` | 三个年级、十五班、600 名学生及家长、27 名教师演示数据 |
| `17_class_name_numeric.sql` | 将班级名称和学生/家长姓名中的班级序号统一为阿拉伯数字 |
| `18_clear_business_data_and_reindex.sql` | 清空通知、作业、成绩、请假等业务记录，并重排保留表主键 |
| `19_demo_midterm_scores.sql` | 演示用：高一至高三期中考试及 5400 条全科成绩 |
| `20_security_rbac.sql` | 权限点、角色权限、刷新令牌与登录锁定字段的可重复迁移及默认权限映射 |
| `21_user_role_registration.sql` | 首次改密字段、角色基础类型、角色管理菜单与权限迁移 |
| `22_notice_enhancements.sql` | 通知类型、置顶、有效期、提醒时间及站内消息中心迁移 |
| `23_assignment_enhancements.sql` | 作业类型、迟交宽限、迟交状态及自动提醒记录迁移 |
| `24_score_enhancements.sql` | 成绩版本、发布状态、修改历史及旧成绩发布兼容迁移 |
| `25_attendance_schema.sql` | 每日考勤、异常提醒记录、考勤权限与角色菜单 |
| `26_backup_schema.sql` | 备份记录、表内容清单、备份权限与管理员菜单 |
| `27_interaction_groups.sql` | 班级群聊表及家长留言附件上传权限 |
| `28_parent_leave_permissions.sql` | 家长提交和撤销孩子请假申请的权限 |
| `init_all.sql` | 一次初始化全部表与测试数据 |

本地初始化顺序：

```powershell
mysql --default-character-set=utf8mb4 -u root -p -e "source database/init_all.sql"
```

也可以逐文件执行：

```powershell
mysql --default-character-set=utf8mb4 -u root -p -e "source database/00_create_database.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/01_foundation_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/02_foundation_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/03_notice_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/04_notice_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/05_assignment_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/06_assignment_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/07_score_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/08_score_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/09_leave_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/10_leave_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/11_growth_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/12_growth_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/13_interaction_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/14_interaction_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/15_operation_log_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/16_statistics_demo_data.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/17_class_name_numeric.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/19_demo_midterm_scores.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/20_security_rbac.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/21_user_role_registration.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/22_notice_enhancements.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/23_assignment_enhancements.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/24_score_enhancements.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/25_attendance_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/26_backup_schema.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/27_interaction_groups.sql"
mysql --default-character-set=utf8mb4 -u root -p home_school_platform -e "source database/28_parent_leave_permissions.sql"
```

`19_demo_midterm_scores.sql` 仅用于演示。正式交付前可删除该文件，并移除 `init_all.sql` 中对它的 `SOURCE` 引用。

测试账号：

| 角色 | 账号 | 初始密码 |
|---|---|---|
| 学校管理员 | `admin` | `Admin@123` |
| 教师 | `teacher01` | `Teacher@123` |
| 学生 | `student01` | `Student@123` |
| 家长 | `parent01` | `Parent@123` |

这些账号只用于本地开发和验收，不能直接用于生产环境。

