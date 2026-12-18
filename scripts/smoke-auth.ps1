param(
    [string]$JavaHome = ""
)

$ErrorActionPreference = "Stop"
$projectRoot = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot "..")).Path
$tempBase = [IO.Path]::GetTempPath().TrimEnd("\\")
$runRoot = Join-Path $tempBase "homeschool-auth-smoke-$PID"
$dataDir = Join-Path $runRoot "mysql-data"
$mysqlBase = "D:\\soft\\mysql"
$mysqld = Join-Path $mysqlBase "bin\\mysqld.exe"
$mysql = Join-Path $mysqlBase "bin\\mysql.exe"
$mysqladmin = Join-Path $mysqlBase "bin\\mysqladmin.exe"
$mysqlPort = 33306
$apiPort = 18080
$mysqlProcess = $null
$apiProcess = $null

function Wait-ForHttp {
    param(
        [string]$Uri,
        [int]$TimeoutSeconds = 45
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    while ((Get-Date) -lt $deadline) {
        try {
            $response = Invoke-WebRequest -UseBasicParsing -Uri $Uri -TimeoutSec 2
            if ($response.StatusCode -eq 200) {
                return
            }
        } catch {
            Start-Sleep -Milliseconds 500
        }
    }
    throw "Timed out waiting for $Uri"
}

function Invoke-JsonPost {
    param(
        [string]$Uri,
        [hashtable]$Body,
        [string]$Token = ""
    )

    $headers = @{}
    if ($Token) {
        $headers.Authorization = "Bearer $Token"
    }
    $json = $Body | ConvertTo-Json -Compress
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    return Invoke-RestMethod `
        -Method Post `
        -Uri $Uri `
        -Headers $headers `
        -ContentType "application/json; charset=utf-8" `
        -Body $bytes
}

function Invoke-JsonPatch {
    param(
        [string]$Uri,
        [hashtable]$Body,
        [string]$Token
    )

    $json = $Body | ConvertTo-Json -Compress
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    return Invoke-RestMethod `
        -Method Patch `
        -Uri $Uri `
        -Headers @{ Authorization = "Bearer $Token" } `
        -ContentType "application/json; charset=utf-8" `
        -Body $bytes
}

function Invoke-JsonPut {
    param(
        [string]$Uri,
        [hashtable]$Body,
        [string]$Token
    )

    $json = $Body | ConvertTo-Json -Compress
    $bytes = [Text.Encoding]::UTF8.GetBytes($json)
    return Invoke-RestMethod `
        -Method Put `
        -Uri $Uri `
        -Headers @{ Authorization = "Bearer $Token" } `
        -ContentType "application/json; charset=utf-8" `
        -Body $bytes
}

function Invoke-Delete {
    param(
        [string]$Uri,
        [string]$Token
    )

    return Invoke-RestMethod `
        -Method Delete `
        -Uri $Uri `
        -Headers @{ Authorization = "Bearer $Token" }
}

function Get-HttpStatus {
    param(
        [scriptblock]$Action
    )

    try {
        & $Action | Out-Null
        return 200
    } catch {
        if ($_.Exception.Response) {
            return [int]$_.Exception.Response.StatusCode
        }
        throw
    }
}

function Invoke-NativeCommand {
    param(
        [string]$FilePath,
        [string[]]$Arguments
    )

    $previousPreference = $ErrorActionPreference
    try {
        $ErrorActionPreference = "Continue"
        & $FilePath @Arguments 2>&1 | Out-Null
        return $LASTEXITCODE
    } finally {
        $ErrorActionPreference = $previousPreference
    }
}

if (-not $JavaHome) {
    $candidate = Join-Path $env:USERPROFILE ".jdks\\ms-17.0.17"
    if (Test-Path -LiteralPath $candidate) {
        $JavaHome = $candidate
    }
}

if (-not $JavaHome -or -not (Test-Path -LiteralPath (Join-Path $JavaHome "bin\\java.exe"))) {
    throw "JDK 17 was not found. Pass its directory with the -JavaHome parameter."
}

if (-not (Test-Path -LiteralPath $mysqld)) {
    throw "MySQL server binary was not found at $mysqld."
}

New-Item -ItemType Directory -Path $runRoot -Force | Out-Null
New-Item -ItemType Directory -Path $dataDir -Force | Out-Null

try {
    $initializeExitCode = Invoke-NativeCommand `
        -FilePath $mysqld `
        -Arguments @(
            "--no-defaults",
            "--initialize-insecure",
            "--basedir=$mysqlBase",
            "--datadir=$dataDir"
        )
    if ($initializeExitCode -ne 0) {
        throw "Failed to initialize the temporary MySQL data directory."
    }

    $mysqlProcess = Start-Process `
        -FilePath $mysqld `
        -ArgumentList @(
            "--no-defaults",
            "--console",
            "--basedir=$mysqlBase",
            "--datadir=$dataDir",
            "--port=$mysqlPort",
            "--bind-address=127.0.0.1",
            "--mysqlx=0",
            "--pid-file=$dataDir\\mysqld.pid",
            "--log-error=$runRoot\\mysql-error.log"
        ) `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $runRoot "mysql.stdout.log") `
        -RedirectStandardError (Join-Path $runRoot "mysql.stderr.log") `
        -PassThru

    $mysqlDeadline = (Get-Date).AddSeconds(45)
    $mysqlReady = $false
    while ((Get-Date) -lt $mysqlDeadline -and -not $mysqlReady) {
        $pingExitCode = Invoke-NativeCommand `
            -FilePath $mysqladmin `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "ping"
            )
        $mysqlReady = $pingExitCode -eq 0
        if (-not $mysqlReady) {
            Start-Sleep -Milliseconds 500
        }
    }
    if (-not $mysqlReady) {
        $serverLog = Join-Path $runRoot "mysql-error.log"
        $standardError = Join-Path $runRoot "mysql.stderr.log"
        $details = @()
        if (Test-Path -LiteralPath $serverLog) {
            $details += Get-Content -LiteralPath $serverLog -Tail 80
        }
        if (Test-Path -LiteralPath $standardError) {
            $details += Get-Content -LiteralPath $standardError -Tail 80
        }
        throw "Temporary MySQL instance did not become ready.`n$($details -join "`n")"
    }

    Push-Location $projectRoot
    try {
        $createDatabaseExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "--execute=source database/00_create_database.sql"
            )
        if ($createDatabaseExitCode -ne 0) {
            throw "Failed to create the smoke-test database."
        }

        $schemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/01_foundation_schema.sql"
            )
        if ($schemaExitCode -ne 0) {
            throw "Failed to create the foundation tables."
        }

        $seedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/02_foundation_data.sql"
            )
        if ($seedExitCode -ne 0) {
            throw "Failed to seed the foundation data."
        }

        $securitySeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/20_security_rbac.sql"
            )
        if ($securitySeedExitCode -ne 0) {
            throw "Failed to seed security and RBAC data."
        }

        $registrationMigrationExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/21_user_role_registration.sql"
            )
        if ($registrationMigrationExitCode -ne 0) {
            throw "Failed to apply the registration and role migration."
        }

        $noticeSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/03_notice_schema.sql"
            )
        if ($noticeSchemaExitCode -ne 0) {
            throw "Failed to create notice tables."
        }

        $noticeSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/04_notice_data.sql"
            )
        if ($noticeSeedExitCode -ne 0) {
            throw "Failed to seed notice data."
        }

        $assignmentSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/05_assignment_schema.sql"
            )
        if ($assignmentSchemaExitCode -ne 0) {
            throw "Failed to create assignment tables."
        }

        $assignmentSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/06_assignment_data.sql"
            )
        if ($assignmentSeedExitCode -ne 0) {
            throw "Failed to seed assignment data."
        }

        $scoreSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/07_score_schema.sql"
            )
        if ($scoreSchemaExitCode -ne 0) {
            throw "Failed to create score tables."
        }

        $scoreSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/08_score_data.sql"
            )
        if ($scoreSeedExitCode -ne 0) {
            throw "Failed to seed score data."
        }

        $leaveSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/09_leave_schema.sql"
            )
        if ($leaveSchemaExitCode -ne 0) {
            throw "Failed to create leave tables."
        }

        $leaveSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/10_leave_data.sql"
            )
        if ($leaveSeedExitCode -ne 0) {
            throw "Failed to seed leave data."
        }

        $attendanceSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/25_attendance_schema.sql"
            )
        if ($attendanceSchemaExitCode -ne 0) {
            throw "Failed to create attendance tables and permissions."
        }

        $backupSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/26_backup_schema.sql"
            )
        if ($backupSchemaExitCode -ne 0) {
            throw "Failed to create backup tables and permissions."
        }

        $groupMessageSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/27_interaction_groups.sql"
            )
        if ($groupMessageSchemaExitCode -ne 0) {
            throw "Failed to create class group chat schema and permissions."
        }

        $parentLeaveMigrationExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/28_parent_leave_permissions.sql"
            )
        if ($parentLeaveMigrationExitCode -ne 0) {
            throw "Failed to grant parent leave submission permissions."
        }

        $growthSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/11_growth_schema.sql"
            )
        if ($growthSchemaExitCode -ne 0) {
            throw "Failed to create growth tables."
        }

        $growthSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/12_growth_data.sql"
            )
        if ($growthSeedExitCode -ne 0) {
            throw "Failed to seed growth data."
        }

        $interactionSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/13_interaction_schema.sql"
            )
        if ($interactionSchemaExitCode -ne 0) {
            throw "Failed to create interaction tables."
        }

        $interactionSeedExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/14_interaction_data.sql"
            )
        if ($interactionSeedExitCode -ne 0) {
            throw "Failed to seed interaction data."
        }

        $auditSchemaExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "home_school_platform",
                "--execute=source database/15_operation_log_schema.sql"
            )
        if ($auditSchemaExitCode -ne 0) {
            throw "Failed to create operation log table."
        }
    } finally {
        Pop-Location
    }

    $resolvedJavaHome = (Resolve-Path -LiteralPath $JavaHome).Path
    $env:JAVA_HOME = $resolvedJavaHome
    $env:DB_URL = "jdbc:mysql://127.0.0.1:$mysqlPort/home_school_platform?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai&allowPublicKeyRetrieval=true&useSSL=false"
    $env:DB_USERNAME = "root"
    $env:DB_PASSWORD = ""
    $env:SERVER_PORT = "$apiPort"
    $env:UPLOAD_ROOT = Join-Path $runRoot "uploads"
    $env:BACKUP_ROOT = Join-Path $runRoot "backups"
    $env:BACKUP_DAILY_INCREMENTAL_CRON = "0 0 0 1 1 *"
    $env:BACKUP_WEEKLY_FULL_CRON = "0 30 0 1 1 *"

    $jar = Join-Path $projectRoot "backend\\target\\home-school-platform-0.1.0-SNAPSHOT.jar"
    if (-not (Test-Path -LiteralPath $jar)) {
        throw "Backend JAR was not found. Run the full build first."
    }

    $apiProcess = Start-Process `
        -FilePath (Join-Path $resolvedJavaHome "bin\\java.exe") `
        -ArgumentList @("-jar", "`"$jar`"") `
        -WorkingDirectory $projectRoot `
        -WindowStyle Hidden `
        -RedirectStandardOutput (Join-Path $runRoot "api.stdout.log") `
        -RedirectStandardError (Join-Path $runRoot "api.stderr.log") `
        -PassThru

    $baseUrl = "http://127.0.0.1:$apiPort"
    Wait-ForHttp -Uri "$baseUrl/v3/api-docs"

    $credentials = @(
        @{ username = "admin"; password = "Admin@123"; role = "ADMIN"; home = "/admin/home" },
        @{ username = "teacher01"; password = "Teacher@123"; role = "TEACHER"; home = "/teacher/home" },
        @{ username = "student01"; password = "Student@123"; role = "STUDENT"; home = "/student/home" },
        @{ username = "parent01"; password = "Parent@123"; role = "PARENT"; home = "/parent/home" }
    )

    $adminToken = ""
    $teacherToken = ""
    $teacherRefreshToken = ""
    $studentToken = ""
    $parentToken = ""
    foreach ($credential in $credentials) {
        $login = Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/login" `
            -Body @{ username = $credential.username; password = $credential.password }
        if ($login.code -ne 0 -or $login.data.user.roles[0] -ne $credential.role) {
            throw "Login or role verification failed for $($credential.username)."
        }
        if ($login.data.user.menus.Count -lt 2 -or $login.data.user.permissions.Count -lt 5) {
            throw "Dynamic menus or permissions were not returned for $($credential.username)."
        }

        $me = Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/auth/me" `
            -Headers @{ Authorization = "Bearer $($login.data.token)" }
        if ($me.code -ne 0 -or $me.data.username -ne $credential.username) {
            throw "Current-user verification failed for $($credential.username)."
        }

        if ($credential.role -eq "ADMIN") {
            $adminToken = $login.data.token
            $logout = Invoke-JsonPost `
                -Uri "$baseUrl/api/v1/auth/logout" `
                -Token $login.data.token `
                -Body @{ refreshToken = $login.data.refreshToken }
            if ($logout.code -ne 0) {
                throw "Logout verification failed."
            }

            $statusAfterLogout = Get-HttpStatus {
                Invoke-RestMethod `
                    -Method Get `
                    -Uri "$baseUrl/api/v1/auth/me" `
                    -Headers @{ Authorization = "Bearer $($login.data.token)" }
            }
            if ($statusAfterLogout -ne 401) {
                throw "The Token was still valid after logout."
            }
        } elseif ($credential.role -eq "STUDENT") {
            $studentToken = $login.data.token
        } elseif ($credential.role -eq "TEACHER") {
            $teacherToken = $login.data.token
            $teacherRefreshToken = $login.data.refreshToken
        } elseif ($credential.role -eq "PARENT") {
            $parentToken = $login.data.token
        }

        [pscustomobject]@{
            Username = $credential.username
            Role = $credential.role
            Home = $credential.home
            Result = "PASS"
        } | Format-Table -AutoSize
    }

    $refreshedSession = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/refresh" `
        -Body @{ refreshToken = $teacherRefreshToken }
    if (
        $refreshedSession.code -ne 0 -or
        -not $refreshedSession.data.token -or
        -not $refreshedSession.data.refreshToken -or
        $refreshedSession.data.refreshToken -eq $teacherRefreshToken
    ) {
        throw "Refresh token rotation failed."
    }
    $teacherToken = $refreshedSession.data.token
    $oldRefreshStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/refresh" `
            -Body @{ refreshToken = $teacherRefreshToken }
    }
    if ($oldRefreshStatus -ne 401) {
        throw "A consumed refresh token remained valid. HTTP $oldRefreshStatus"
    }

    $invalidPasswordStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/login" `
            -Body @{ username = "admin"; password = "WrongPassword1" }
    }
    if ($invalidPasswordStatus -ne 401) {
        throw "Invalid credentials did not return HTTP 401."
    }

    $nonAdminStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/admin/users?page=1&size=10" `
            -Headers @{ Authorization = "Bearer $studentToken" }
    }
    if ($nonAdminStatus -ne 403) {
        throw "A student could access an administrator endpoint. HTTP $nonAdminStatus"
    }

    $adminLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{ username = "admin"; password = "Admin@123" }
    $adminToken = $adminLogin.data.token
    $adminHeaders = @{ Authorization = "Bearer $adminToken" }

    $roleCount = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/roles" `
        -Headers $adminHeaders).data.Count
    if ($roleCount -ne 4) {
        throw "Administrator role listing returned $roleCount roles instead of 4."
    }

    $suffix = "$PID"
    $teacherUser = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/users" `
        -Token $adminToken `
        -Body @{
            username = "teacher_smoke_$suffix"
            password = "SmokeTeacher1"
            realName = "Org Smoke Teacher"
            roleCode = "TEACHER"
            identifier = "TS$suffix"
            gender = "MALE"
            title = "Smoke Title"
            specialty = "Math"
            hireDate = "2026-09-01"
        }
    $studentUser = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/users" `
        -Token $adminToken `
        -Body @{
            username = "student_smoke_$suffix"
            password = "SmokeStudent1"
            realName = "Org Smoke Student"
            roleCode = "STUDENT"
            identifier = "SS$suffix"
            gender = "FEMALE"
            birthDate = "2010-01-01"
            enrollmentDate = "2026-09-01"
        }
    $parentUser = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/users" `
        -Token $adminToken `
        -Body @{
            username = "parent_smoke_$suffix"
            password = "SmokeParent1"
            realName = "Org Smoke Parent"
            roleCode = "PARENT"
            gender = "FEMALE"
            occupation = "Smoke Occupation"
        }

    $phoneSuffix = $suffix.ToString().PadLeft(8, "0")
    if ($phoneSuffix.Length -gt 8) {
        $phoneSuffix = $phoneSuffix.Substring($phoneSuffix.Length - 8)
    }
    $registeredParentPhone = "139$phoneSuffix"
    $registeredStudentPhone = "136$phoneSuffix"
    $registeredParent = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/register" `
        -Body @{
            username = "reg_parent_$suffix"
            password = "RegParent1"
            confirmPassword = "RegParent1"
            realName = "Registered Parent"
            phone = $registeredParentPhone
            email = "reg_parent_$suffix@example.test"
            roleCode = "PARENT"
        }
    $registeredStudent = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/register" `
        -Body @{
            username = "reg_student_$suffix"
            password = "RegStudent1"
            confirmPassword = "RegStudent1"
            realName = "Registered Student"
            phone = $registeredStudentPhone
            roleCode = "STUDENT"
            identifier = "RS$suffix"
            gender = "FEMALE"
        }
    if (-not $registeredParent.data.id -or -not $registeredStudent.data.id) {
        throw "Public student/parent registration failed."
    }
    $phoneLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = $registeredParentPhone
            password = "RegParent1"
        }
    if (
        $phoneLogin.code -ne 0 -or
        $phoneLogin.data.user.username -ne "reg_parent_$suffix" -or
        $phoneLogin.data.user.mustChangePassword
    ) {
        throw "Phone-number login or registration state verification failed."
    }

    $initialTeacherLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "teacher_smoke_$suffix"
            password = "SmokeTeacher1"
        }
    if (-not $initialTeacherLogin.data.user.mustChangePassword) {
        throw "Administrator-created user was not marked for first-login password change."
    }
    $firstLoginBlockedStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/assignments/manage?page=1&size=10" `
            -Headers @{ Authorization = "Bearer $($initialTeacherLogin.data.token)" }
    }
    if ($firstLoginBlockedStatus -ne 403) {
        throw "First-login user accessed business APIs before changing password."
    }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/auth/password" `
        -Token $initialTeacherLogin.data.token `
        -Body @{
            currentPassword = "SmokeTeacher1"
            newPassword = "SmokeTeacher2"
            confirmPassword = "SmokeTeacher2"
        } | Out-Null
    $teacherSmokePassword = "SmokeTeacher2"
    $changedTeacherLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "teacher_smoke_$suffix"
            password = $teacherSmokePassword
        }
    if (
        $changedTeacherLogin.code -ne 0 -or
        $changedTeacherLogin.data.user.mustChangePassword
    ) {
        throw "First-login password change did not clear the forced-change flag."
    }

    $importHeader = "登录账号,初始密码,姓名,角色编码,手机号,邮箱,工号/学号,性别,职称,专业方向,入职日期,出生日期,入学日期,职业,紧急联系电话"
    $importValid = @(
        "import_parent_$suffix",
        "ImportPass1",
        "Imported Parent",
        "PARENT",
        "137$phoneSuffix",
        "import_parent_$suffix@example.test",
        "", "", "", "", "", "", "", "", ""
    ) -join ","
    $importInvalid = @(
        "import_bad_$suffix",
        "weak",
        "Invalid Import",
        "PARENT",
        "", "", "", "", "", "", "", "", "", "", ""
    ) -join ","
    $importCsv = Join-Path $runRoot "users-import.csv"
    [System.IO.File]::WriteAllText(
        $importCsv,
        $importHeader + "`n" + $importValid + "`n" + $importInvalid + "`n",
        [System.Text.UTF8Encoding]::new($false))
    $importTemplate = Join-Path $runRoot "user-import-template.xlsx"
    & curl.exe -sS `
        -H "Authorization: Bearer $adminToken" `
        "$baseUrl/api/v1/admin/users/import-template" `
        -o $importTemplate
    if (
        -not (Test-Path -LiteralPath $importTemplate) -or
        [System.IO.File]::ReadAllBytes($importTemplate).Length -lt 100 -or
        [System.IO.File]::ReadAllBytes($importTemplate)[0] -ne 0x50
    ) {
        throw "User import template was not a valid XLSX file."
    }
    $importRaw = & curl.exe -sS `
        -X POST `
        -H "Authorization: Bearer $adminToken" `
        -F "file=@$importCsv;type=text/csv" `
        "$baseUrl/api/v1/admin/users/import"
    $importResult = $importRaw | ConvertFrom-Json
    if (
        $importResult.code -ne 0 -or
        $importResult.data.successCount -ne 1 -or
        $importResult.data.failureCount -ne 1
    ) {
        throw "User batch import did not return the expected partial result."
    }
    $importedLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "137$phoneSuffix"
            password = "ImportPass1"
        }
    if (
        $importedLogin.code -ne 0 -or
        -not $importedLogin.data.user.mustChangePassword
    ) {
        throw "Batch-imported user could not log in or was not forced to change password."
    }

    $weakPasswordStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/admin/users" `
            -Token $adminToken `
            -Body @{
                username = "weak_smoke_$suffix"
                password = "weakpassword"
                realName = "Weak Password User"
                roleCode = "PARENT"
            }
    }
    if ($weakPasswordStatus -ne 400) {
        throw "Weak password was not rejected. HTTP $weakPasswordStatus"
    }

    $lockUser = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/users" `
        -Token $adminToken `
        -Body @{
            username = "lock_smoke_$suffix"
            password = "LockPass1"
            realName = "Lock Policy User"
            roleCode = "PARENT"
        }
    for ($attempt = 1; $attempt -le 4; $attempt++) {
        $attemptStatus = Get-HttpStatus {
            Invoke-JsonPost `
                -Uri "$baseUrl/api/v1/auth/login" `
                -Body @{ username = "lock_smoke_$suffix"; password = "WrongPass1" }
        }
        if ($attemptStatus -ne 401) {
            throw "Login failure $attempt returned HTTP $attemptStatus instead of 401."
        }
    }
    $fifthFailureStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/login" `
            -Body @{ username = "lock_smoke_$suffix"; password = "WrongPass1" }
    }
    if ($fifthFailureStatus -ne 423) {
        throw "Fifth failed login returned HTTP $fifthFailureStatus instead of 423."
    }
    $lockedCorrectStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/login" `
            -Body @{ username = "lock_smoke_$suffix"; password = "LockPass1" }
    }
    if ($lockedCorrectStatus -ne 423) {
        throw "Locked account accepted a correct password. HTTP $lockedCorrectStatus"
    }
    Invoke-JsonPatch `
        -Uri "$baseUrl/api/v1/admin/users/$($lockUser.data.id)/status" `
        -Token $adminToken `
        -Body @{ status = "ENABLED" } | Out-Null
    $unlockedLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{ username = "lock_smoke_$suffix"; password = "LockPass1" }
    if ($unlockedLogin.code -ne 0) {
        throw "Administrator could not unlock the account by re-enabling it."
    }

    $teacherProfile = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/options/teachers" `
        -Headers $adminHeaders).data |
        Where-Object { $_.label -eq "Org Smoke Teacher" } |
        Select-Object -First 1
    $studentProfile = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/options/students" `
        -Headers $adminHeaders).data |
        Where-Object { $_.label -eq "Org Smoke Student" } |
        Select-Object -First 1
    $parentProfile = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/options/parents" `
        -Headers $adminHeaders).data |
        Where-Object { $_.label -eq "Org Smoke Parent" } |
        Select-Object -First 1
    if (-not $teacherProfile -or -not $studentProfile -or -not $parentProfile) {
        throw "Created personnel profiles were not returned by option queries."
    }

    $grade = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/grades" `
        -Token $adminToken `
        -Body @{
            gradeName = "Grade2-$suffix"
            gradeLevel = 2
            sortOrder = 2
            status = "ENABLED"
        }
    $class = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/classes" `
        -Token $adminToken `
        -Body @{
            gradeId = $grade.data.id
            className = "TestClass"
            academicYear = "2026-2027"
            graduationYear = 2028
            status = "ENABLED"
        }
    $binding = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/parent-bindings" `
        -Token $adminToken `
        -Body @{
            parentId = $parentProfile.id
            studentId = $studentProfile.id
            relationship = "MOTHER"
            isPrimary = 1
        }
    $assignment = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/teacher-assignments" `
        -Token $adminToken `
        -Body @{
            teacherId = $teacherProfile.id
            classId = $class.data.id
            subjectId = 2
            relationType = "SUBJECT"
            startDate = "2026-09-01"
        }
    $studentClass = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/student-classes" `
        -Token $adminToken `
        -Body @{
            studentId = $studentProfile.id
            classId = $class.data.id
            startDate = "2026-09-01"
        }

    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/users/$($teacherUser.data.id)" `
        -Token $adminToken `
        -Body @{
            realName = "Org Smoke Teacher Updated"
            phone = ""
            email = ""
        } | Out-Null
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/grades/$($grade.data.id)" `
        -Token $adminToken `
        -Body @{
            gradeName = "Grade2Updated-$suffix"
            gradeLevel = 2
            sortOrder = 2
            status = "ENABLED"
        } | Out-Null
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/classes/$($class.data.id)" `
        -Token $adminToken `
        -Body @{
            gradeId = $grade.data.id
            className = "TestClassUpdated"
            academicYear = "2026-2027"
            graduationYear = 2028
            status = "ENABLED"
        } | Out-Null

    $deleteGrade = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/grades" `
        -Token $adminToken `
        -Body @{
            gradeName = "DeleteGrade-$suffix"
            gradeLevel = 3
            sortOrder = 3
            status = "ENABLED"
        }
    $deleteClass = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/classes" `
        -Token $adminToken `
        -Body @{
            gradeId = $deleteGrade.data.id
            className = "DeleteClass"
            academicYear = "2026-2027"
            status = "ENABLED"
        }
    Invoke-Delete `
        -Uri "$baseUrl/api/v1/admin/classes/$($deleteClass.data.id)" `
        -Token $adminToken | Out-Null
    Invoke-Delete `
        -Uri "$baseUrl/api/v1/admin/grades/$($deleteGrade.data.id)" `
        -Token $adminToken | Out-Null
    $missingCreatedId = (
        -not $teacherUser.data.id -or
        -not $studentUser.data.id -or
        -not $parentUser.data.id -or
        -not $class.data.id -or
        -not $binding.data.id -or
        -not $assignment.data.id -or
        -not $studentClass.data.id
    )
    if ($missingCreatedId) {
        throw "One or more organization creation calls did not return an ID."
    }

    $teacherPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/users?page=1&size=20&roleCode=TEACHER&keyword=$suffix" `
        -Headers $adminHeaders
    $bindingPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/parent-bindings?page=1&size=20&keyword=$suffix" `
        -Headers $adminHeaders
    $assignmentPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/teacher-assignments?page=1&size=20&keyword=$suffix" `
        -Headers $adminHeaders
    $studentClassPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/student-classes?page=1&size=20&keyword=$suffix" `
        -Headers $adminHeaders
    $missingPageData = (
        $teacherPage.data.total -lt 1 -or
        $bindingPage.data.total -lt 1 -or
        $assignmentPage.data.total -lt 1 -or
        $studentClassPage.data.total -lt 1
    )
    if ($missingPageData) {
        throw "One or more organization query pages did not return the created data."
    }

    Invoke-JsonPatch `
        -Uri "$baseUrl/api/v1/admin/parent-bindings/$($binding.data.id)/status" `
        -Token $adminToken `
        -Body @{ status = "REVOKED" } | Out-Null
    Invoke-RestMethod `
        -Method Patch `
        -Uri "$baseUrl/api/v1/admin/teacher-assignments/$($assignment.data.id)/end" `
        -Headers $adminHeaders | Out-Null

    $uploadSource = Join-Path $runRoot "notice-smoke.txt"
    [IO.File]::WriteAllText($uploadSource, "notice smoke attachment", [Text.Encoding]::UTF8)
    $uploadRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $adminToken" `
        --form "file=@$uploadSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Attachment upload request failed."
    }
    $upload = $uploadRaw | ConvertFrom-Json
    if ($upload.code -ne 0 -or -not $upload.data.id) {
        throw "Attachment upload did not return an attachment ID."
    }
    $tempDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($upload.data.id)/download"
    if ($tempDownloadStatus -ne "403") {
        throw "An unbound temporary attachment was downloadable by another user."
    }

    $draftNotice = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices" `
        -Token $adminToken `
        -Body @{
            title = "Smoke school notice $suffix"
            content = "<strong>Safe notice content</strong><script>alert('xss')</script><a href='javascript:alert(1)'>unsafe link</a>"
            noticeType = "EXAM"
            isTop = $true
            expiresAt = (Get-Date).AddDays(7).ToString("yyyy-MM-ddTHH:mm:ss")
            scopeType = "ALL"
            attachmentIds = @($upload.data.id)
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/publish" `
        -Token $adminToken `
        -Body @{} | Out-Null
    $gradeNotice = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices" `
        -Token $adminToken `
        -Body @{
            title = "Smoke grade notice $suffix"
            content = "Published grade notice content for smoke testing."
            scopeType = "GRADE"
            gradeId = 1
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($gradeNotice.data.id)/publish" `
        -Token $adminToken `
        -Body @{} | Out-Null

    $studentNotices = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notices?page=1&size=20&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    if ($studentNotices.data.total -lt 2) {
        throw "Published ALL or GRADE notices were not visible to the student."
    }
    $topNotice = $studentNotices.data.records |
        Where-Object { $_.id -eq $draftNotice.data.id } |
        Select-Object -First 1
    if (
        -not $topNotice -or
        $topNotice.noticeType -ne "EXAM" -or
        $topNotice.isTop -ne 1 -or
        $studentNotices.data.records[0].id -ne $draftNotice.data.id
    ) {
        throw "Notice type, pinned ordering, or expiry metadata was not returned correctly."
    }
    $sanitizedNotice = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    if (
        $sanitizedNotice.data.content -notmatch "<strong>" -or
        $sanitizedNotice.data.content -match "<script" -or
        $sanitizedNotice.data.content -match "javascript:"
    ) {
        throw "Rich-text XSS sanitization failed."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/read" `
        -Token $studentToken `
        -Body @{} | Out-Null
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/read" `
        -Token $studentToken `
        -Body @{} | Out-Null
    $noticeReaders = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/readers?page=1&size=20" `
        -Headers $adminHeaders
    if ($noticeReaders.data.total -ne 1) {
        throw "Idempotent notice read test failed."
    }
    $studentNotificationPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notifications/my?page=1&size=50" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $publishedNotification = $studentNotificationPage.data.records |
        Where-Object {
            $_.noticeId -eq $draftNotice.data.id -and
            $_.notificationType -eq "NOTICE_PUBLISHED"
        } |
        Select-Object -First 1
    if (-not $publishedNotification -or $publishedNotification.isRead -ne 1) {
        throw "Published notice in-app notification was missing or not marked read."
    }

    $downloadPath = Join-Path $runRoot "downloaded-notice.txt"
    $downloadStatus = & curl.exe `
        --silent `
        --output $downloadPath `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($upload.data.id)/download"
    if ($downloadStatus -ne "200" -or -not (Test-Path -LiteralPath $downloadPath)) {
        throw "Authorized attachment download failed."
    }

    $teacherNotice = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices" `
        -Token $teacherToken `
        -Body @{
            title = "Smoke class notice $suffix"
            content = "Class notice visible to class students and parents."
            scopeType = "CLASS"
            classId = 1
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($teacherNotice.data.id)/publish" `
        -Token $teacherToken `
        -Body @{} | Out-Null
    $parentNotices = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notices?page=1&size=20&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentNotices.data.total -lt 1) {
        throw "A class notice was not visible to a bound parent."
    }
    $reminderResult = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/remind" `
        -Token $adminToken `
        -Body @{}
    if ($reminderResult.data.remindedCount -lt 1) {
        throw "Manual unread reminder did not generate any recipient notifications."
    }
    $parentNotificationPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notifications/my?page=1&size=50" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    $reminderNotification = $parentNotificationPage.data.records |
        Where-Object {
            $_.noticeId -eq $draftNotice.data.id -and
            $_.notificationType -eq "NOTICE_REMINDER"
        } |
        Select-Object -First 1
    if (-not $reminderNotification) {
        throw "Parent did not receive the notice reminder in the message center."
    }
    $teacherAllNoticeStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/notices" `
            -Token $teacherToken `
            -Body @{
                title = "Forbidden all notice"
                content = "This request must be rejected."
                scopeType = "ALL"
            }
    }
    if ($teacherAllNoticeStatus -ne 403) {
        throw "A teacher could publish an ALL notice."
    }

    $expireNoticeSql = "UPDATE notice SET expires_at = DATE_SUB(NOW(), INTERVAL 1 HOUR), published_at = DATE_SUB(NOW(), INTERVAL 25 HOUR) WHERE id = $($gradeNotice.data.id)"
    $expireNoticeExitCode = Invoke-NativeCommand `
        -FilePath $mysql `
        -Arguments @(
            "--protocol=TCP",
            "--host=127.0.0.1",
            "--port=$mysqlPort",
            "--user=root",
            "--default-character-set=utf8mb4",
            "home_school_platform",
            "--execute=$expireNoticeSql"
        )
    if ($expireNoticeExitCode -ne 0) {
        throw "Failed to prepare expired notice test data."
    }
    $studentVisibleAfterExpire = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notices?page=1&size=20&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    if (@($studentVisibleAfterExpire.data.records | Where-Object { $_.id -eq $gradeNotice.data.id }).Count -ne 0) {
        throw "An expired notice remained visible to students."
    }
    $lateWithdrawStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/notices/$($gradeNotice.data.id)/withdraw" `
            -Token $adminToken `
            -Body @{}
    }
    if ($lateWithdrawStatus -ne 409) {
        throw "A notice published more than 24 hours ago could still be withdrawn."
    }

    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)/withdraw" `
        -Token $adminToken `
        -Body @{} | Out-Null
    $withdrawnDetailStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/notices/$($draftNotice.data.id)" `
            -Headers @{ Authorization = "Bearer $studentToken" }
    }
    $withdrawnDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($upload.data.id)/download"
    if ($withdrawnDetailStatus -ne 403 -or $withdrawnDownloadStatus -ne "403") {
        throw "Withdrawn notice visibility checks failed."
    }

    $deadline = (Get-Date).AddDays(30).ToString("yyyy-MM-ddTHH:mm:ss")
    $assignmentUploadSource = Join-Path $runRoot "assignment-smoke.txt"
    [IO.File]::WriteAllText(
        $assignmentUploadSource,
        "assignment smoke attachment",
        [Text.Encoding]::UTF8)
    $assignmentUploadRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$assignmentUploadSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Assignment attachment upload failed."
    }
    $assignmentUpload = $assignmentUploadRaw | ConvertFrom-Json
    $assignmentDraft = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments" `
        -Token $teacherToken `
        -Body @{
            title = "AssignmentSmoke$suffix"
            content = "<h2>Complete the smoke assignment</h2><p>Submit a file.</p><script>alert('x')</script>"
            assignmentType = "WRITTEN"
            classId = 1
            subjectId = 2
            deadline = $deadline
            lateSubmitHours = 12
            maxScore = 100
            attachmentIds = @($assignmentUpload.data.id)
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)/publish" `
        -Token $teacherToken `
        -Body @{} | Out-Null

    $studentAssignment = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $assignmentEnhancementFailed = (
        $studentAssignment.data.submissionStatus -ne "UNSUBMITTED" -or
        $studentAssignment.data.assignmentType -ne "WRITTEN" -or
        $studentAssignment.data.lateSubmitHours -ne 12 -or
        -not $studentAssignment.data.content.Contains("<h2>") -or
        $studentAssignment.data.content.Contains("<script") -or
        $studentAssignment.data.content.Contains("alert(")
    )
    if ($assignmentEnhancementFailed) {
        throw "Assignment type, late window, or rich-text sanitization was incorrect."
    }
    $assignmentDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($assignmentUpload.data.id)/download"
    if ($assignmentDownloadStatus -ne "200") {
        throw "An authorized student could not download the assignment attachment."
    }

    $submissionUploadSource = Join-Path $runRoot "submission-smoke.txt"
    [IO.File]::WriteAllText(
        $submissionUploadSource,
        "student submission attachment",
        [Text.Encoding]::UTF8)
    $submissionUploadRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $studentToken" `
        --form "file=@$submissionUploadSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Student submission attachment upload failed."
    }
    $submissionUpload = $submissionUploadRaw | ConvertFrom-Json
    $submissionResult = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)/submission" `
        -Token $studentToken `
        -Body @{
            content = "Student smoke submission."
            attachmentIds = @($submissionUpload.data.id)
        }
    $submissionId = $submissionResult.data.submissionId

    $submissionPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)/submissions?page=1&size=20" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    if ($submissionPage.data.total -lt 1) {
        throw "Teacher submission list did not return the submitted student."
    }
    $parentSubmissionDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $parentToken" `
        "$baseUrl/api/v1/files/$($submissionUpload.data.id)/download"
    if ($parentSubmissionDownloadStatus -ne "200") {
        throw "A bound parent could not download the child's submission attachment."
    }

    $overMaxGradeStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/submissions/$submissionId/grade" `
            -Token $teacherToken `
            -Body @{ score = 101; comment = "Invalid score" }
    }
    if ($overMaxGradeStatus -ne 400) {
        throw "An over-max assignment score was not rejected."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/submissions/$submissionId/grade" `
        -Token $teacherToken `
        -Body @{ score = 95; comment = "Well done." } | Out-Null
    $gradedDetail = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $gradeCheckFailed = (
        $gradedDetail.data.submissionStatus -ne "GRADED" -or
        [decimal]$gradedDetail.data.score -ne 95
    )
    if ($gradeCheckFailed) {
        throw "Student graded assignment result was incorrect."
    }
    $parentAssignments = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments?page=1&size=20&studentId=1&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    $parentAssignmentCheckFailed = (
        $parentAssignments.data.total -lt 1 -or
        $parentAssignments.data.records[0].submissionStatus -ne "GRADED"
    )
    if ($parentAssignmentCheckFailed) {
        throw "Parent assignment completion view failed."
    }
    $unboundChildStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/assignments?page=1&size=20&studentId=999" `
            -Headers @{ Authorization = "Bearer $parentToken" }
    }
    if ($unboundChildStatus -ne 403) {
        throw "A parent could query an unbound child's assignments."
    }

    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/submissions/$submissionId/return" `
        -Token $teacherToken `
        -Body @{ reason = "Please add more detail." } | Out-Null
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)/submission" `
        -Token $studentToken `
        -Body @{
            content = "Student resubmission with more detail."
            attachmentIds = @($submissionUpload.data.id)
        } | Out-Null
    $resubmittedDetail = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $resubmissionCheckFailed = (
        $resubmittedDetail.data.submissionStatus -ne "SUBMITTED" -or
        $resubmittedDetail.data.attemptCount -ne 2
    )
    if ($resubmissionCheckFailed) {
        throw "Returned assignment resubmission failed."
    }

    $batchGradeCount = (
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/submissions/batch-grade" `
            -Token $teacherToken `
            -Body @{
                assignmentId = $assignmentDraft.data.id
                records = @(
                    @{
                        submissionId = $submissionId
                        score = 88
                        comment = "Batch grading smoke comment."
                    }
                )
            }
    ).data
    $batchGradedDetail = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($assignmentDraft.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $batchGradeFailed = (
        $batchGradeCount -ne 1 -or
        $batchGradedDetail.data.submissionStatus -ne "GRADED" -or
        [decimal]$batchGradedDetail.data.score -ne 88 -or
        $batchGradedDetail.data.teacherComment -ne "Batch grading smoke comment."
    )
    if ($batchGradeFailed) {
        throw "Assignment batch grading failed."
    }

    $lateDraft = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments" `
        -Token $teacherToken `
        -Body @{
            title = "LateAssignmentSmoke$suffix"
            content = "This assignment tests the late-submission window."
            assignmentType = "ORAL"
            classId = 1
            subjectId = 2
            deadline = $deadline
            lateSubmitHours = 2
            maxScore = 100
            attachmentIds = @()
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments/$($lateDraft.data.id)/publish" `
        -Token $teacherToken `
        -Body @{} | Out-Null
    $backdateOneHourExitCode = Invoke-NativeCommand `
        -FilePath $mysql `
        -Arguments @(
            "--protocol=TCP",
            "--host=127.0.0.1",
            "--port=$mysqlPort",
            "--user=root",
            "home_school_platform",
            "--execute=UPDATE assignment SET deadline = DATE_SUB(NOW(), INTERVAL 1 HOUR) WHERE id = $($lateDraft.data.id)"
        )
    if ($backdateOneHourExitCode -ne 0) {
        throw "Failed to backdate the assignment for late-submission testing."
    }
    $lateSubmission = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/assignments/$($lateDraft.data.id)/submission" `
        -Token $studentToken `
        -Body @{
            content = "Submitted during the late-submission grace period."
            attachmentIds = @()
        }
    $lateSubmissionId = $lateSubmission.data.submissionId
    $lateDetail = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($lateDraft.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $lateSubmissionPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/$($lateDraft.data.id)/submissions?page=1&size=20&status=LATE" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $lateManagePage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/assignments/manage?page=1&size=20&keyword=LateAssignmentSmoke$suffix" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $lateSubmissionVisible = @(
        $lateSubmissionPage.data.records |
            Where-Object { $_.submissionId -eq $lateSubmissionId -and $_.status -eq "LATE" }
    ).Count -eq 1
    $lateManageVisible = @(
        $lateManagePage.data.records |
            Where-Object { $_.id -eq $lateDraft.data.id -and $_.lateCount -ge 1 }
    ).Count -eq 1
    if (
        $lateDetail.data.submissionStatus -ne "LATE" -or
        -not $lateSubmissionVisible -or
        -not $lateManageVisible
    ) {
        throw "Late assignment submission, filtering, or summary count failed."
    }
    $backdateExpiredExitCode = Invoke-NativeCommand `
        -FilePath $mysql `
        -Arguments @(
            "--protocol=TCP",
            "--host=127.0.0.1",
            "--port=$mysqlPort",
            "--user=root",
            "home_school_platform",
            "--execute=UPDATE assignment SET deadline = DATE_SUB(NOW(), INTERVAL 3 HOUR) WHERE id = $($lateDraft.data.id)"
        )
    if ($backdateExpiredExitCode -ne 0) {
        throw "Failed to expire the assignment late-submission window."
    }
    $expiredLateStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/assignments/$($lateDraft.data.id)/submission" `
            -Token $studentToken `
            -Body @{
                content = "This submission is after the late deadline."
                attachmentIds = @()
            }
    }
    if ($expiredLateStatus -ne 409) {
        throw "A submission after the late window was not rejected."
    }

    $teacherOutsideClassStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/assignments" `
            -Token $teacherToken `
            -Body @{
                title = "Forbidden class assignment"
                content = "This assignment must be rejected."
                classId = $class.data.id
                subjectId = 2
                deadline = $deadline
                maxScore = 100
            }
    }
    if ($teacherOutsideClassStatus -ne 403) {
        throw "A teacher could publish an assignment to an untaught class."
    }

    $examPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/exams?page=1&size=20" `
        -Headers $adminHeaders
    if ($examPage.data.total -lt 1) {
        throw "Examination page did not return seeded data."
    }

    $smokeSubject = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/subjects" `
        -Token $adminToken `
        -Body @{
            subjectCode = "SMOKE$suffix"
            subjectName = "Smoke Subject $suffix"
            defaultFullScore = 100
            sortOrder = 99
            status = "ENABLED"
        }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/subjects/$($smokeSubject.data.id)" `
        -Token $adminToken `
        -Body @{
            subjectCode = "SMOKE$suffix"
            subjectName = "Smoke Subject Updated $suffix"
            defaultFullScore = 100
            sortOrder = 99
            status = "ENABLED"
        } | Out-Null
    Invoke-Delete `
        -Uri "$baseUrl/api/v1/admin/subjects/$($smokeSubject.data.id)" `
        -Token $adminToken | Out-Null

    $smokeExam = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/exams" `
        -Token $adminToken `
        -Body @{
            name = "ScoreExam$suffix"
            examType = "QUIZ"
            gradeId = 1
            classId = 1
            academicYear = "2026-2027"
            term = "Term1"
            examDate = "2026-11-20"
            status = "PUBLISHED"
        }
    $workspaceOptions = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/workspace-options" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $matchingExam = $workspaceOptions.data.exams |
        Where-Object { $_.id -eq $smokeExam.data.id } |
        Select-Object -First 1
    if (-not $matchingExam) {
        throw "Teacher score workspace did not include the assigned-class exam."
    }

    $scoreRoster = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/entry?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $scoreRecords = @()
    for ($index = 0; $index -lt $scoreRoster.data.Count; $index++) {
        $rosterStudent = $scoreRoster.data[$index]
        $initialScore = if ($rosterStudent.studentId -eq 1) {
            130
        } else {
            100 + ($index % 30)
        }
        $scoreRecords += @{
            studentId = $rosterStudent.studentId
            score = $initialScore
            absent = $false
            remark = "Roster score"
        }
    }
    $scoreBatch = @{
        examId = $smokeExam.data.id
        classId = 1
        subjectId = 2
        changeReason = "阶段性成绩录入"
        records = $scoreRecords
    }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/scores/batch" `
        -Token $teacherToken `
        -Body $scoreBatch | Out-Null
    $studentScoreRecord = $scoreBatch.records |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    $studentScoreRecord.score = 135
    $studentScoreRecord.remark = "Updated score"
    $scoreBatch.changeReason = "复核后调整"
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/scores/batch" `
        -Token $teacherToken `
        -Body $scoreBatch | Out-Null

    $entryRows = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/entry?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $studentScore = $entryRows.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if (
        -not $studentScore -or
        [decimal]$studentScore.score -ne 135 -or
        [int]$studentScore.classRank -lt 1
    ) {
        throw "Score unique upsert or class rank was incorrect."
    }

    $statistics = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/statistics?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $expectedAverage = (
        $scoreBatch.records |
            ForEach-Object { [decimal]$_.score } |
            Measure-Object -Average
    ).Average
    if (
        [math]::Abs([decimal]$statistics.data.averageScore - [decimal]$expectedAverage) -gt 0.01 -or
        $statistics.data.releaseStatus -ne "UNPUBLISHED" -or
        @($statistics.data.distribution).Count -ne 5 -or
        $null -eq $statistics.data.passRate -or
        $null -eq $statistics.data.excellentRate
    ) {
        throw "Class score statistics were incorrect."
    }

    $invalidScoreStatus = Get-HttpStatus {
        Invoke-JsonPut `
            -Uri "$baseUrl/api/v1/scores/batch" `
            -Token $teacherToken `
            -Body @{
                examId = $smokeExam.data.id
                classId = 1
                subjectId = 2
                records = @(
                    @{
                        studentId = 1
                        score = 151
                        absent = $false
                    }
                )
            }
    }
    if ($invalidScoreStatus -ne 400) {
        throw "A score above the subject full score was not rejected."
    }
    $untaughtSubjectStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/scores/entry?examId=$($smokeExam.data.id)&classId=1&subjectId=1" `
            -Headers @{ Authorization = "Bearer $teacherToken" }
    }
    if ($untaughtSubjectStatus -ne 403) {
        throw "A teacher accessed score entry for an untaught subject."
    }

    $scoreTemplateSource = Join-Path $runRoot "score-import-template.xlsx"
    $scoreTemplateStatus = & curl.exe `
        --silent `
        --show-error `
        --output $scoreTemplateSource `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $teacherToken" `
        "$baseUrl/api/v1/scores/import-template?examId=$($smokeExam.data.id)&classId=1&subjectId=2"
    $scoreTemplateBytes = [IO.File]::ReadAllBytes($scoreTemplateSource)
    $scoreTemplateFailed = (
        $scoreTemplateStatus -ne "200" -or
        $scoreTemplateBytes.Length -lt 200 -or
        $scoreTemplateBytes[0] -ne 0x50 -or
        $scoreTemplateBytes[1] -ne 0x4B
    )
    if ($scoreTemplateFailed) {
        throw "The score import template was not a valid XLSX file."
    }

    $scoreImportStudent = $scoreRoster.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    $scoreImportSource = Join-Path $runRoot "score-import.csv"
    $scoreCsv = "学号,姓名,分数,是否缺考,备注`n" +
        "$($scoreImportStudent.studentNo),导入学生,137,否,CSV import"
    [IO.File]::WriteAllText($scoreImportSource, $scoreCsv, [Text.Encoding]::UTF8)
    $scoreImportRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$scoreImportSource;type=text/csv" `
        "$baseUrl/api/v1/scores/import?examId=$($smokeExam.data.id)&classId=1&subjectId=2"
    if ($LASTEXITCODE -ne 0) {
        throw "Score import request failed."
    }
    $scoreImportResult = $scoreImportRaw | ConvertFrom-Json
    if (
        $scoreImportResult.code -ne 0 -or
        -not $scoreImportResult.data.imported -or
        $scoreImportResult.data.successCount -ne 1
    ) {
        throw "Valid score CSV rows were not imported atomically."
    }
    $invalidScoreImportSource = Join-Path $runRoot "score-import-invalid.csv"
    $invalidScoreCsv = "学号,姓名,分数,是否缺考,备注`n" +
        "$($scoreImportStudent.studentNo),有效行,139,否,ShouldRollback`n" +
        "UNKNOWN_SCORE_STUDENT,无效行,120,否,InvalidStudent"
    [IO.File]::WriteAllText(
        $invalidScoreImportSource,
        $invalidScoreCsv,
        [Text.Encoding]::UTF8)
    $invalidScoreImportRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$invalidScoreImportSource;type=text/csv" `
        "$baseUrl/api/v1/scores/import?examId=$($smokeExam.data.id)&classId=1&subjectId=2"
    if ($LASTEXITCODE -ne 0) {
        throw "Invalid score import request failed unexpectedly."
    }
    $invalidScoreImportResult = $invalidScoreImportRaw | ConvertFrom-Json
    if (
        $invalidScoreImportResult.code -ne 0 -or
        $invalidScoreImportResult.data.imported -or
        $invalidScoreImportResult.data.failureCount -lt 1
    ) {
        throw "A score import with an invalid student was not rejected as a whole batch."
    }
    $scoreAfterInvalidImport = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/entry?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $importedStudentScore = $scoreAfterInvalidImport.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if ([decimal]$importedStudentScore.score -ne 137) {
        throw "A failed score import partially changed a valid row."
    }

    $scoreExportSource = Join-Path $runRoot "score-export.xlsx"
    $scoreExportStatus = & curl.exe `
        --silent `
        --show-error `
        --output $scoreExportSource `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $teacherToken" `
        "$baseUrl/api/v1/scores/export?examId=$($smokeExam.data.id)&classId=1"
    $scoreExportBytes = [IO.File]::ReadAllBytes($scoreExportSource)
    if (
        $scoreExportStatus -ne "200" -or
        $scoreExportBytes.Length -lt 200 -or
        $scoreExportBytes[0] -ne 0x50 -or
        $scoreExportBytes[1] -ne 0x4B
    ) {
        throw "The class score export was not a valid XLSX file."
    }

    $hiddenScoreReport = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/report" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $hiddenSmokeScore = $hiddenScoreReport.data.items |
        Where-Object { $_.examId -eq $smokeExam.data.id -and $_.subjectId -eq 2 } |
        Select-Object -First 1
    if ($hiddenSmokeScore) {
        throw "Unpublished scores were visible to the student."
    }

    $publishScoreResult = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/scores/publish" `
        -Token $teacherToken `
        -Body @{
            examId = $smokeExam.data.id
            classId = 1
            subjectId = 2
        }
    if ($publishScoreResult.data.notifiedCount -lt 1) {
        throw "Publishing scores did not notify students or parents."
    }
    $publishedStatistics = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/statistics?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    if ($publishedStatistics.data.releaseStatus -ne "PUBLISHED") {
        throw "Published score statistics did not expose the published state."
    }

    $studentScoreReport = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/report" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $reportedScore = $studentScoreReport.data.items |
        Where-Object { $_.examId -eq $smokeExam.data.id -and $_.subjectId -eq 2 } |
        Select-Object -First 1
    if (
        -not $reportedScore -or
        [decimal]$reportedScore.score -ne 137 -or
        [int]$reportedScore.classRank -lt 1 -or
        [int]$reportedScore.classSize -ne $scoreRoster.data.Count
    ) {
        throw "Student score report did not contain the published score or class rank."
    }
    $studentNotifications = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notifications/my?page=1&size=50" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $scoreReleaseNotice = $studentNotifications.data.records |
        Where-Object {
            $_.notificationType -eq "SCORE_RELEASE" -and
            $_.title -eq "考试成绩已发布"
        } |
        Select-Object -First 1
    if (-not $scoreReleaseNotice) {
        throw "The score release notification was not delivered to the student."
    }
    $parentScoreReport = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/report?studentId=1" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    $parentScoreReportFailed = (
        $parentScoreReport.data.studentId -ne 1 -or
        $parentScoreReport.data.items.Count -lt 1
    )
    if ($parentScoreReportFailed) {
        throw "Parent score report failed."
    }
    $unboundScoreReportStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/scores/report?studentId=999" `
            -Headers @{ Authorization = "Bearer $parentToken" }
    }
    if ($unboundScoreReportStatus -ne 403) {
        throw "A parent accessed an unbound child's score report."
    }

    $teacherPublishedEditStatus = Get-HttpStatus {
        Invoke-JsonPut `
            -Uri "$baseUrl/api/v1/scores/batch" `
            -Token $teacherToken `
            -Body @{
                examId = $smokeExam.data.id
                classId = 1
                subjectId = 2
                changeReason = "Unauthorized post-publish edit"
                records = @(
                    @{
                        studentId = 1
                        score = 138
                        absent = $false
                        remark = "Unauthorized"
                    }
                )
            }
    }
    if ($teacherPublishedEditStatus -ne 409) {
        throw "A teacher modified a published score without administrator authorization."
    }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/scores/batch" `
        -Token $adminToken `
        -Body @{
            examId = $smokeExam.data.id
            classId = 1
            subjectId = 2
            changeReason = "管理员复核后更正"
            records = @(
                @{
                    studentId = 1
                    score = 138
                    absent = $false
                    remark = "Administrator corrected"
                }
            )
        } | Out-Null
    $scoreHistory = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/history?examId=$($smokeExam.data.id)&classId=1&subjectId=2" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $latestScoreHistory = $scoreHistory.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if (
        -not $latestScoreHistory -or
        [decimal]$latestScoreHistory.newScore -ne 138 -or
        $latestScoreHistory.changeReason -ne "管理员复核后更正"
    ) {
        throw "Published score modification history was incorrect."
    }

    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/scores/withdraw" `
        -Token $adminToken `
        -Body @{
            examId = $smokeExam.data.id
            classId = 1
            subjectId = 2
        } | Out-Null
    $withdrawnScoreReport = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/scores/report" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $withdrawnSmokeScore = $withdrawnScoreReport.data.items |
        Where-Object { $_.examId -eq $smokeExam.data.id -and $_.subjectId -eq 2 } |
        Select-Object -First 1
    if ($withdrawnSmokeScore) {
        throw "Withdrawn scores remained visible to the student."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/scores/publish" `
        -Token $adminToken `
        -Body @{
            examId = $smokeExam.data.id
            classId = 1
            subjectId = 2
        } | Out-Null

    $deleteExamWithScoreStatus = Get-HttpStatus {
        Invoke-Delete `
            -Uri "$baseUrl/api/v1/admin/exams/$($smokeExam.data.id)" `
            -Token $adminToken
    }
    if ($deleteExamWithScoreStatus -ne 409) {
        throw "An examination with scores could be deleted."
    }

    $attendanceDate = (Get-Date).ToString("yyyy-MM-dd")
    $attendanceMonth = $attendanceDate.Substring(0, 7)
    $attendanceClasses = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/classes" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $homeroomClass = $attendanceClasses.data |
        Where-Object { $_.id -eq 1 } |
        Select-Object -First 1
    if (-not $homeroomClass) {
        throw "Homeroom teacher attendance class options were incomplete."
    }
    $attendanceRoster = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/entry?classId=1&attendanceDate=$attendanceDate" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $attendanceRecords = @()
    foreach ($rosterItem in $attendanceRoster.data) {
        $attendanceStatus = if ($rosterItem.studentId -eq 1) {
            "ABSENT"
        } elseif ($rosterItem.studentId -eq 2) {
            "LATE"
        } elseif ($rosterItem.studentId -eq 3) {
            "EARLY_LEAVE"
        } else {
            "NORMAL"
        }
        $attendanceRecord = @{
            studentId = $rosterItem.studentId
            status = $attendanceStatus
            remark = $null
        }
        if ($attendanceStatus -ne "NORMAL") {
            $attendanceRecord.remark = "Smoke attendance"
        }
        $attendanceRecords += $attendanceRecord
    }
    $attendanceSaveResult = Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/attendance/batch" `
        -Token $teacherToken `
        -Body @{
            classId = 1
            attendanceDate = $attendanceDate
            records = $attendanceRecords
        }
    if ($attendanceSaveResult.data.notifiedParents -lt 1) {
        throw "Attendance anomaly did not notify the bound parent."
    }
    $attendanceAfterSave = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/entry?classId=1&attendanceDate=$attendanceDate" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $studentAttendance = $attendanceAfterSave.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if (-not $studentAttendance.recorded -or $studentAttendance.status -ne "ABSENT") {
        throw "Daily attendance registration did not persist correctly."
    }

    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/attendance/batch" `
        -Token $teacherToken `
        -Body @{
            classId = 1
            attendanceDate = $attendanceDate
            records = @(
                @{
                    studentId = 1
                    status = "LATE"
                    remark = "Same-day correction"
                }
            )
        } | Out-Null
    $attendanceAfterCorrection = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/entry?classId=1&attendanceDate=$attendanceDate" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $correctedStudentAttendance = $attendanceAfterCorrection.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if ($correctedStudentAttendance.status -ne "LATE") {
        throw "Same-day attendance correction was not saved."
    }

    $lockedAttendanceStatus = Get-HttpStatus {
        Invoke-JsonPut `
            -Uri "$baseUrl/api/v1/attendance/batch" `
            -Token $teacherToken `
            -Body @{
                classId = 1
                attendanceDate = (Get-Date).AddDays(-1).ToString("yyyy-MM-dd")
                records = @(
                    @{
                        studentId = 1
                        status = "NORMAL"
                        remark = "Historical change"
                    }
                )
            }
    }
    if ($lockedAttendanceStatus -ne 409) {
        throw "Previous-day attendance was not locked."
    }

    $attendanceMonthStart = "$attendanceMonth-01"
    $attendanceSummary = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/class-summary?classId=1&fromDate=$attendanceMonthStart&toDate=$attendanceDate" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $summaryStudent = $attendanceSummary.data |
        Where-Object { $_.studentId -eq 1 } |
        Select-Object -First 1
    if (
        -not $summaryStudent -or
        $summaryStudent.recordedCount -lt 1 -or
        $summaryStudent.lateCount -lt 1
    ) {
        throw "Class attendance monthly summary was incorrect."
    }

    $studentAttendanceMonth = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/monthly?month=$attendanceMonth" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $todayAttendance = $studentAttendanceMonth.data.days |
        Where-Object { $_.date -eq $attendanceDate } |
        Select-Object -First 1
    if (-not $todayAttendance -or $todayAttendance.status -ne "LATE") {
        throw "Student attendance calendar did not contain the current-day status."
    }
    $parentAttendanceMonth = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/monthly?studentId=1&month=$attendanceMonth" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentAttendanceMonth.data.studentId -ne 1) {
        throw "Parent attendance calendar did not load the bound child."
    }
    $unboundAttendanceStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/attendance/monthly?studentId=999&month=$attendanceMonth" `
            -Headers @{ Authorization = "Bearer $parentToken" }
    }
    if ($unboundAttendanceStatus -ne 403) {
        throw "A parent viewed an unbound child's attendance."
    }
    $parentNotifications = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/notifications/my?page=1&size=50" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    $attendanceAlert = $parentNotifications.data.records |
        Where-Object { $_.notificationType -eq "ATTENDANCE_ALERT" } |
        Select-Object -First 1
    if (-not $attendanceAlert) {
        throw "Attendance anomaly notification was not delivered to the parent."
    }

    $leaveStart = (Get-Date).Date.AddDays(60).AddHours(8)
    $leaveEnd = $leaveStart.AddHours(8)
    $leaveProofSource = Join-Path $runRoot "leave-proof-smoke.txt"
    [IO.File]::WriteAllText(
        $leaveProofSource,
        "leave proof attachment",
        [Text.Encoding]::UTF8)
    $leaveProofRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $studentToken" `
        --form "file=@$leaveProofSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    $leaveProof = $leaveProofRaw | ConvertFrom-Json
    $leaveCreateBody = @{
        leaveType = "SICK"
        startAt = $leaveStart.ToString("yyyy-MM-ddTHH:mm:ss")
        endAt = $leaveEnd.ToString("yyyy-MM-ddTHH:mm:ss")
        reason = "Smoke leave request"
        attachmentIds = @($leaveProof.data.id)
    }
    $createdLeave = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves" `
        -Token $studentToken `
        -Body $leaveCreateBody
    $overlapLeaveStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/leaves" `
            -Token $studentToken `
            -Body @{
                leaveType = "OTHER"
                startAt = $leaveStart.AddMinutes(30).ToString("yyyy-MM-ddTHH:mm:ss")
                endAt = $leaveEnd.AddMinutes(30).ToString("yyyy-MM-ddTHH:mm:ss")
                reason = "Overlapping request"
            }
    }
    if ($overlapLeaveStatus -ne 409) {
        throw "An overlapping leave request was not rejected."
    }

    $parentLeaveStart = (Get-Date).Date.AddDays(70).AddHours(8)
    $parentLeaveEnd = $parentLeaveStart.AddHours(6)
    $parentCreatedLeave = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves" `
        -Token $parentToken `
        -Body @{
            studentId = 1
            leaveType = "PERSONAL"
            startAt = $parentLeaveStart.ToString("yyyy-MM-ddTHH:mm:ss")
            endAt = $parentLeaveEnd.ToString("yyyy-MM-ddTHH:mm:ss")
            reason = "Parent submitted leave request"
            attachmentIds = @()
        }
    if (-not $parentCreatedLeave.data.id) {
        throw "A bound parent could not submit a leave request for the child."
    }
    $unboundParentLeaveStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/leaves" `
            -Token $parentToken `
            -Body @{
                studentId = 999
                leaveType = "OTHER"
                startAt = $parentLeaveStart.ToString("yyyy-MM-ddTHH:mm:ss")
                endAt = $parentLeaveEnd.ToString("yyyy-MM-ddTHH:mm:ss")
                reason = "Unbound child leave"
                attachmentIds = @()
            }
    }
    if ($unboundParentLeaveStatus -ne 403) {
        throw "A parent submitted leave for an unbound student."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves/$($parentCreatedLeave.data.id)/cancel" `
        -Token $parentToken `
        -Body @{} | Out-Null
    $parentCancelledLeave = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/leaves/$($parentCreatedLeave.data.id)" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentCancelledLeave.data.status -ne "CANCELLED") {
        throw "Parent could not cancel the pending leave request."
    }

    $leaveApprovalPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/leaves/approval?page=1&size=20&status=PENDING" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $createdLeaveVisible = $leaveApprovalPage.data.records |
        Where-Object { $_.id -eq $createdLeave.data.id } |
        Select-Object -First 1
    if (-not $createdLeaveVisible) {
        throw "Homeroom teacher approval list did not contain the pending leave."
    }

    $otherTeacherLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "teacher_smoke_$suffix"
            password = $teacherSmokePassword
        }
    $otherTeacherToken = $otherTeacherLogin.data.token
    $otherTeacherApprovalStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/leaves/$($createdLeave.data.id)/decision" `
            -Token $otherTeacherToken `
            -Body @{
                decision = "APPROVED"
                opinion = "Should be rejected"
            }
    }
    if ($otherTeacherApprovalStatus -ne 403) {
        throw "A non-homeroom teacher approved a leave request."
    }

    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves/$($createdLeave.data.id)/decision" `
        -Token $teacherToken `
        -Body @{
            decision = "APPROVED"
            opinion = "Approved for medical treatment."
        } | Out-Null
    $leaveAttendanceMonth = $leaveStart.ToString("yyyy-MM")
    $leaveAttendanceDate = $leaveStart.ToString("yyyy-MM-dd")
    $leaveAttendanceCalendar = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/attendance/monthly?month=$leaveAttendanceMonth" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $leaveAttendanceDay = $leaveAttendanceCalendar.data.days |
        Where-Object { $_.date -eq $leaveAttendanceDate } |
        Select-Object -First 1
    if (-not $leaveAttendanceDay -or $leaveAttendanceDay.status -ne "LEAVE") {
        throw "Approved leave was not synchronized to attendance."
    }
    $repeatDecisionStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/leaves/$($createdLeave.data.id)/decision" `
            -Token $teacherToken `
            -Body @{
                decision = "REJECTED"
                opinion = "Duplicate decision"
            }
    }
    if ($repeatDecisionStatus -ne 409) {
        throw "A leave request could be approved twice."
    }

    $studentLeaveDetail = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/leaves/$($createdLeave.data.id)" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    if ($studentLeaveDetail.data.status -ne "APPROVED") {
        throw "Student could not see the approved leave status."
    }
    $parentLeavePage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/leaves?page=1&size=20&studentId=1" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentLeavePage.data.total -lt 1) {
        throw "Parent leave history was empty."
    }
    $leaveProofDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $parentToken" `
        "$baseUrl/api/v1/files/$($leaveProof.data.id)/download"
    if ($leaveProofDownloadStatus -ne "200") {
        throw "Bound parent could not download leave proof."
    }

    $secondLeaveStart = $leaveStart.AddDays(2)
    $secondLeaveEnd = $secondLeaveStart.AddHours(2)
    $secondLeave = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves" `
        -Token $studentToken `
        -Body @{
            leaveType = "PERSONAL"
            startAt = $secondLeaveStart.ToString("yyyy-MM-ddTHH:mm:ss")
            endAt = $secondLeaveEnd.ToString("yyyy-MM-ddTHH:mm:ss")
            reason = "Leave to cancel"
        }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/leaves/$($secondLeave.data.id)/cancel" `
        -Token $studentToken `
        -Body @{} | Out-Null
    $adminLeavePage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/leaves?page=1&size=50" `
        -Headers $adminHeaders
    if ($adminLeavePage.data.total -lt 2) {
        throw "Administrator leave record list failed."
    }

    $growthVisibleProofSource = Join-Path $runRoot "growth-visible-smoke.txt"
    [IO.File]::WriteAllText(
        $growthVisibleProofSource,
        "growth visible attachment",
        [Text.Encoding]::UTF8)
    $growthVisibleProofRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$growthVisibleProofSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    $growthVisibleProof = $growthVisibleProofRaw | ConvertFrom-Json
    $visibleGrowth = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/growth-records" `
        -Token $teacherToken `
        -Body @{
            studentId = 1
            category = "HONOR"
            title = "GrowthVisible$suffix"
            content = "Visible growth record for student and parent."
            occurredAt = "2026-11-20"
            visibleToParent = $true
            attachmentIds = @($growthVisibleProof.data.id)
        }

    $growthPrivateProofSource = Join-Path $runRoot "growth-private-smoke.txt"
    [IO.File]::WriteAllText(
        $growthPrivateProofSource,
        "growth private attachment",
        [Text.Encoding]::UTF8)
    $growthPrivateProofRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$growthPrivateProofSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    $growthPrivateProof = $growthPrivateProofRaw | ConvertFrom-Json
    $privateGrowth = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/growth-records" `
        -Token $teacherToken `
        -Body @{
            studentId = 1
            category = "COMPREHENSIVE"
            title = "GrowthPrivate$suffix"
            content = "Internal homeroom growth note."
            occurredAt = "2026-11-21"
            visibleToParent = $false
            attachmentIds = @($growthPrivateProof.data.id)
        }

    $nonHomeroomGrowthStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/growth-records" `
            -Token $otherTeacherToken `
            -Body @{
                studentId = 1
                category = "STUDY"
                title = "ForbiddenGrowth$suffix"
                content = "This must be rejected."
                occurredAt = "2026-11-20"
                visibleToParent = $true
            }
    }
    if ($nonHomeroomGrowthStatus -ne 403) {
        throw "A non-homeroom teacher created a growth record."
    }

    $teacherGrowthPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/growth-records/manage?page=1&size=20&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    if ($teacherGrowthPage.data.total -lt 2) {
        throw "Homeroom teacher growth management list failed."
    }
    $studentGrowthPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/growth-records?page=1&size=20&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    if ($studentGrowthPage.data.total -ne 2) {
        throw "Student growth archive did not contain both records."
    }
    $parentGrowthPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/growth-records?page=1&size=20&studentId=1&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentGrowthPage.data.total -ne 1) {
        throw "Parent growth archive visibility filter failed."
    }
    $visibleGrowthDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $parentToken" `
        "$baseUrl/api/v1/files/$($growthVisibleProof.data.id)/download"
    $privateGrowthDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $parentToken" `
        "$baseUrl/api/v1/files/$($growthPrivateProof.data.id)/download"
    if ($visibleGrowthDownloadStatus -ne "200" -or $privateGrowthDownloadStatus -ne "403") {
        throw "Growth attachment visibility checks failed."
    }

    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/growth-records/$($visibleGrowth.data.id)" `
        -Token $teacherToken `
        -Body @{
            studentId = 1
            category = "HONOR"
            title = "GrowthVisibleUpdated$suffix"
            content = "Updated visible growth record."
            occurredAt = "2026-11-20"
            visibleToParent = $true
            attachmentIds = @($growthVisibleProof.data.id)
        } | Out-Null
    $disposableGrowth = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/growth-records" `
        -Token $teacherToken `
        -Body @{
            studentId = 1
            category = "ACTIVITY"
            title = "GrowthDelete$suffix"
            content = "Disposable growth record."
            occurredAt = "2026-11-22"
            visibleToParent = $true
        }
    Invoke-Delete `
        -Uri "$baseUrl/api/v1/growth-records/$($disposableGrowth.data.id)" `
        -Token $teacherToken | Out-Null
    $adminGrowthPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/growth-records?page=1&size=50&keyword=$suffix" `
        -Headers $adminHeaders
    if ($adminGrowthPage.data.total -lt 2) {
        throw "Administrator growth archive list failed."
    }

    $parentTeacherOptions = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/options/teachers?studentId=1" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if ($parentTeacherOptions.data.Count -lt 1) {
        throw "Parent message teacher options were empty."
    }
    $messageImageSource = Join-Path $runRoot "message-image.png"
    $messageImageBytes = [Convert]::FromBase64String(
        "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mNk+A8AAQUBAScY42YAAAAASUVORK5CYII=")
    [IO.File]::WriteAllBytes($messageImageSource, $messageImageBytes)
    $messageImageRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $parentToken" `
        --form "file=@$messageImageSource;type=image/png" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Parent message image upload failed."
    }
    $messageImage = $messageImageRaw | ConvertFrom-Json
    if ($messageImage.code -ne 0) {
        throw "Parent did not receive permission to upload message images."
    }
    $teacherReplySource = Join-Path $runRoot "teacher-reply-smoke.txt"
    [IO.File]::WriteAllText(
        $teacherReplySource,
        "teacher reply file",
        [Text.Encoding]::UTF8)
    $teacherReplyFileRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$teacherReplySource;type=text/plain" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Teacher reply file upload failed."
    }
    $teacherReplyFile = $teacherReplyFileRaw | ConvertFrom-Json
    if ($teacherReplyFile.code -ne 0) {
        throw "Teacher reply file upload did not succeed."
    }
    $studentMessage = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages" `
        -Token $studentToken `
        -Body @{
            studentId = 1
            teacherId = 1
            subject = "StudentMessage$suffix"
            content = "Student interaction smoke message."
        }
    $parentMessage = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages" `
        -Token $parentToken `
        -Body @{
            studentId = 1
            teacherId = 1
            subject = "ParentMessage$suffix"
            content = "Parent interaction smoke message."
            attachmentIds = @($messageImage.data.id)
        }
    $invalidTeacherMessageStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/messages" `
            -Token $studentToken `
            -Body @{
                studentId = 1
                teacherId = $teacherProfile.id
                subject = "InvalidTeacher$suffix"
                content = "This teacher does not teach the current class."
            }
    }
    if ($invalidTeacherMessageStatus -ne 403) {
        throw "A student could message a teacher outside the current class."
    }
    $unboundParentMessageStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/messages" `
            -Token $parentToken `
            -Body @{
                studentId = 999
                teacherId = 1
                subject = "UnboundChild$suffix"
                content = "Must be rejected."
            }
    }
    if ($unboundParentMessageStatus -ne 403) {
        throw "A parent sent a message for an unbound child."
    }

    $teacherInbox = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/received?page=1&size=30&keyword=$suffix" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    if ($teacherInbox.data.total -lt 2) {
        throw "Teacher inbox did not contain both new messages."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)/read" `
        -Token $teacherToken `
        -Body @{} | Out-Null
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)/replies" `
        -Token $teacherToken `
        -Body @{
            content = "Teacher reply for parent smoke test."
            attachmentIds = @($teacherReplyFile.data.id)
        } | Out-Null
    $parentThread = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    $parentThreadFailed = (
        $parentThread.data.message.status -ne "REPLIED" -or
        $parentThread.data.replies.Count -lt 1 -or
        @($parentThread.data.message.attachments).Count -lt 1 -or
        @($parentThread.data.replies[0].attachments).Count -lt 1
    )
    if ($parentThreadFailed) {
        throw "Parent could not see the teacher reply."
    }
    $parentImageDownloadStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $parentToken" `
        "$baseUrl/api/v1/files/$($messageImage.data.id)/download"
    if ($parentImageDownloadStatus -ne "200") {
        throw "Parent could not download the image attached to the message."
    }
    $studentParentImageStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($messageImage.data.id)/download"
    if ($studentParentImageStatus -ne 403) {
        throw "A student downloaded an attachment from a non-participant message."
    }
    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)/replies" `
        -Token $parentToken `
        -Body @{ content = "Parent follow-up reply." } | Out-Null
    $teacherThread = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    if ($teacherThread.data.message.status -ne "UNREAD") {
        throw "Initiator follow-up did not mark the conversation unread."
    }
    $nonParticipantMessageStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)" `
            -Headers @{ Authorization = "Bearer $otherTeacherToken" }
    }
    if ($nonParticipantMessageStatus -ne 403) {
        throw "A non-participant teacher accessed a message thread."
    }

    Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)/close" `
        -Token $teacherToken `
        -Body @{} | Out-Null
    $closedReplyStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/messages/$($parentMessage.data.id)/replies" `
            -Token $parentToken `
            -Body @{ content = "Reply after close must fail." }
    }
    if ($closedReplyStatus -ne 409) {
        throw "A closed message accepted a new reply."
    }
    $adminMessages = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/received?page=1&size=50&keyword=$suffix" `
        -Headers $adminHeaders
    if ($adminMessages.data.total -lt 2) {
        throw "Administrator message audit list failed."
    }

    $groupImageRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $parentToken" `
        --form "file=@$messageImageSource;type=image/png" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Parent group image upload failed."
    }
    $groupImage = $groupImageRaw | ConvertFrom-Json
    $groupFileSource = Join-Path $runRoot "group-chat-file.txt"
    [IO.File]::WriteAllText(
        $groupFileSource,
        "class group chat file",
        [Text.Encoding]::UTF8)
    $groupFileRaw = & curl.exe `
        --silent `
        --show-error `
        --request POST `
        --header "Authorization: Bearer $teacherToken" `
        --form "file=@$groupFileSource;type=text/plain" `
        "$baseUrl/api/v1/files"
    if ($LASTEXITCODE -ne 0) {
        throw "Teacher group file upload failed."
    }
    $groupFile = $groupFileRaw | ConvertFrom-Json

    $studentGroups = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/groups" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $studentClassGroup = $studentGroups.data |
        Where-Object { $_.classId -eq 1 } |
        Select-Object -First 1
    if (-not $studentClassGroup) {
        throw "Student class group chat was not accessible."
    }
    $parentGroups = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/groups" `
        -Headers @{ Authorization = "Bearer $parentToken" }
    if (@($parentGroups.data | Where-Object { $_.classId -eq 1 }).Count -ne 1) {
        throw "Bound parent did not receive access to the child's class group."
    }
    $parentGroupMessage = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/groups/1" `
        -Token $parentToken `
        -Body @{
            content = ""
            attachmentIds = @($groupImage.data.id)
        }
    $teacherGroupMessage = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/messages/groups/1" `
        -Token $teacherToken `
        -Body @{
            content = "Teacher group chat smoke message $suffix"
            attachmentIds = @($groupFile.data.id)
        }
    $studentGroupChat = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/groups/1?limit=100" `
        -Headers @{ Authorization = "Bearer $studentToken" }
    $studentSeesParentGroupMessage = @(
        $studentGroupChat.data.messages |
            Where-Object {
                $_.id -eq $parentGroupMessage.data.id -and
                @($_.attachments).Count -eq 1
            }
    ).Count -eq 1
    $studentSeesTeacherGroupMessage = @(
        $studentGroupChat.data.messages |
            Where-Object {
                $_.id -eq $teacherGroupMessage.data.id -and
                @($_.attachments).Count -eq 1
            }
    ).Count -eq 1
    if (-not $studentSeesParentGroupMessage -or -not $studentSeesTeacherGroupMessage) {
        throw "Class group messages or their attachments were not visible to the student."
    }
    $studentGroupImageStatus = & curl.exe `
        --silent `
        --output NUL `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $studentToken" `
        "$baseUrl/api/v1/files/$($groupImage.data.id)/download"
    if ($studentGroupImageStatus -ne "200") {
        throw "Student could not download an image from the class group chat."
    }
    $otherTeacherGroupStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/messages/groups/1" `
            -Headers @{ Authorization = "Bearer $otherTeacherToken" }
    }
    if ($otherTeacherGroupStatus -ne 403) {
        throw "A teacher outside the class accessed its group chat."
    }
    $adminGroups = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/groups" `
        -Headers $adminHeaders
    if (@($adminGroups.data | Where-Object { $_.classId -eq 1 }).Count -ne 1) {
        throw "Administrator group chat audit list was incomplete."
    }
    $adminGroupRead = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/messages/groups/1" `
        -Headers $adminHeaders
    if ($adminGroupRead.data.messages.Count -lt 2) {
        throw "Administrator could not read class group messages."
    }
    $adminGroupSendStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/messages/groups/1" `
            -Token $adminToken `
            -Body @{ content = "Administrator must be read-only."; attachmentIds = @() }
    }
    if ($adminGroupSendStatus -ne 403) {
        throw "An administrator could send a class group message."
    }

    $adminDashboard = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/dashboard/admin" `
        -Headers $adminHeaders
    $adminDashboardFailed = (
        $adminDashboard.data.studentCount -lt 1 -or
        $adminDashboard.data.teacherCount -lt 1 -or
        $adminDashboard.data.parentCount -lt 1 -or
        $adminDashboard.data.classCount -lt 1 -or
        $adminDashboard.data.publishedNoticeCount -lt 1
    )
    if ($adminDashboardFailed) {
        throw "Administrator dashboard statistics were incorrect."
    }
    $teacherDashboard = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/dashboard/teacher" `
        -Headers @{ Authorization = "Bearer $teacherToken" }
    $teacherDashboardFailed = (
        $teacherDashboard.data.classCount -lt 1 -or
        $teacherDashboard.data.studentCount -lt 1 -or
        $teacherDashboard.data.publishedAssignmentCount -lt 1 -or
        $teacherDashboard.data.pendingGradingCount -lt 1 -or
        $teacherDashboard.data.pendingLeaveCount -lt 1
    )
    if ($teacherDashboardFailed) {
        throw "Teacher dashboard statistics were incorrect."
    }
    $studentDashboardStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/dashboard/admin" `
            -Headers @{ Authorization = "Bearer $studentToken" }
    }
    if ($studentDashboardStatus -ne 403) {
        throw "A student accessed the administrator dashboard."
    }
    $operationLogs = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/operation-logs?page=1&size=50" `
        -Headers $adminHeaders
    if ($operationLogs.data.total -lt 20) {
        throw "Operation log audit records were incomplete."
    }
    $failedOperationLogs = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/operation-logs?page=1&size=20&resultCode=409" `
        -Headers $adminHeaders
    if ($failedOperationLogs.data.total -lt 1) {
        throw "Operation log result-code filtering failed."
    }
    $studentAuditStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/admin/operation-logs?page=1&size=10" `
            -Headers @{ Authorization = "Bearer $studentToken" }
    }
    if ($studentAuditStatus -ne 403) {
        throw "A student accessed operation logs."
    }

    $backupSchedule = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/backups/schedule" `
        -Headers $adminHeaders
    if (
        -not $backupSchedule.data.enabled -or
        $backupSchedule.data.enabledBusinessTables -lt 20
    ) {
        throw "Automatic backup schedule or business table metadata was incorrect."
    }
    $fullBackup = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/backups/create" `
        -Token $adminToken `
        -Body @{
            backupType = "FULL"
            note = "Smoke test full backup"
        }
    $fullBackupCheckFailed = (
        $fullBackup.data.status -ne "SUCCESS" -or
        $fullBackup.data.backupType -ne "FULL" -or
        $fullBackup.data.includedTableCount -ne $fullBackup.data.tableCount -or
        $fullBackup.data.fileSize -lt 100 -or
        $fullBackup.data.checksumSha256.Length -ne 64
    )
    if ($fullBackupCheckFailed) {
        throw "Manual full backup did not produce a valid backup record."
    }
    $backupDownloadPath = Join-Path $runRoot "backup-download.json.gz"
    $backupDownloadStatus = & curl.exe `
        --silent `
        --show-error `
        --output $backupDownloadPath `
        --write-out "%{http_code}" `
        --header "Authorization: Bearer $adminToken" `
        "$baseUrl/api/v1/admin/backups/$($fullBackup.data.id)/download"
    $backupDownloadBytes = [IO.File]::ReadAllBytes($backupDownloadPath)
    if (
        $backupDownloadStatus -ne "200" -or
        $backupDownloadBytes.Length -lt 100 -or
        $backupDownloadBytes[0] -ne 0x1F -or
        $backupDownloadBytes[1] -ne 0x8B
    ) {
        throw "Full backup download was not a valid gzip archive."
    }

    $backupSubjectOne = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/subjects" `
        -Token $adminToken `
        -Body @{
            subjectCode = "BKU1$suffix"
            subjectName = "Backup Subject One $suffix"
            defaultFullScore = 100
            sortOrder = 101
            status = "ENABLED"
        }
    $incrementalBackup = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/backups/create" `
        -Token $adminToken `
        -Body @{
            backupType = "INCREMENTAL"
            note = "Smoke test incremental backup"
        }
    if (
        $incrementalBackup.data.status -ne "SUCCESS" -or
        $incrementalBackup.data.backupType -ne "INCREMENTAL" -or
        $incrementalBackup.data.baseBackupId -ne $fullBackup.data.id
    ) {
        throw "Incremental backup did not reference the full backup."
    }
    $backupSubjectTwo = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/subjects" `
        -Token $adminToken `
        -Body @{
            subjectCode = "BKU2$suffix"
            subjectName = "Backup Subject Two $suffix"
            defaultFullScore = 100
            sortOrder = 102
            status = "ENABLED"
        }
    $badRestoreConfirmationStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/admin/backups/$($incrementalBackup.data.id)/restore" `
            -Token $adminToken `
            -Body @{
                confirmationText = "restore"
                note = "Invalid confirmation"
            }
    }
    if ($badRestoreConfirmationStatus -ne 400) {
        throw "Backup restore accepted an invalid confirmation phrase."
    }
    $incrementalRestore = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/backups/$($incrementalBackup.data.id)/restore" `
        -Token $adminToken `
        -Body @{
            confirmationText = "RESTORE"
            note = "Smoke incremental restore"
        }
    $chainApplied = (
        @($incrementalRestore.data.appliedBackupIds) -contains $fullBackup.data.id -and
        @($incrementalRestore.data.appliedBackupIds) -contains $incrementalBackup.data.id
    )
    if (
        -not $incrementalRestore.data.safetyBackupId -or
        -not $chainApplied -or
        $incrementalRestore.data.restoredTableCount -lt 1
    ) {
        throw "Incremental backup restore did not apply the complete backup chain."
    }
    $subjectsAfterIncrementalRestore = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/subjects?page=1&size=100&keyword=$suffix" `
        -Headers $adminHeaders
    $subjectOneExists = @(
        $subjectsAfterIncrementalRestore.data.records |
            Where-Object { $_.id -eq $backupSubjectOne.data.id }
    ).Count -eq 1
    $subjectTwoExists = @(
        $subjectsAfterIncrementalRestore.data.records |
            Where-Object { $_.id -eq $backupSubjectTwo.data.id }
    ).Count -eq 1
    if (-not $subjectOneExists -or $subjectTwoExists) {
        throw "Incremental restore did not reproduce the selected point in time."
    }

    $safetyRestore = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/backups/$($incrementalRestore.data.safetyBackupId)/restore" `
        -Token $adminToken `
        -Body @{
            confirmationText = "RESTORE"
            note = "Smoke restore pre-restore safety backup"
        }
    $subjectsAfterSafetyRestore = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/subjects?page=1&size=100&keyword=$suffix" `
        -Headers $adminHeaders
    $subjectTwoRestored = @(
        $subjectsAfterSafetyRestore.data.records |
            Where-Object { $_.id -eq $backupSubjectTwo.data.id }
    ).Count -eq 1
    if (-not $subjectTwoRestored) {
        throw "Restoring the automatic pre-restore safety backup failed."
    }
    $backupPage = Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/backups?page=1&size=50" `
        -Headers $adminHeaders
    $preRestoreRecord = $backupPage.data.records |
        Where-Object {
            $_.id -eq $incrementalRestore.data.safetyBackupId -and
            $_.triggerType -eq "PRE_RESTORE"
        } |
        Select-Object -First 1
    if (-not $preRestoreRecord) {
        throw "Pre-restore safety backup was not recorded."
    }
    $studentBackupStatus = Get-HttpStatus {
        Invoke-RestMethod `
            -Method Get `
            -Uri "$baseUrl/api/v1/admin/backups?page=1&size=10" `
            -Headers @{ Authorization = "Bearer $studentToken" }
    }
    if ($studentBackupStatus -ne 403) {
        throw "A student accessed the administrator backup API."
    }

    Invoke-JsonPatch `
        -Uri "$baseUrl/api/v1/admin/users/$($teacherUser.data.id)/status" `
        -Token $adminToken `
        -Body @{ status = "DISABLED" } | Out-Null
    $disabledLoginStatus = Get-HttpStatus {
        Invoke-JsonPost `
            -Uri "$baseUrl/api/v1/auth/login" `
            -Body @{
                username = "teacher_smoke_$suffix"
                password = $teacherSmokePassword
            }
    }
    if ($disabledLoginStatus -ne 401) {
        throw "A disabled teacher account could still log in."
    }

    Push-Location $projectRoot
    try {
        $initAllExitCode = Invoke-NativeCommand `
            -FilePath $mysql `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "--default-character-set=utf8mb4",
                "--execute=source database/init_all.sql"
            )
        if ($initAllExitCode -ne 0) {
            throw "Unified database initialization script failed."
        }
    } finally {
        Pop-Location
    }

    $roles = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/roles" `
        -Headers $adminHeaders).data
    $studentRole = $roles | Where-Object { $_.roleCode -eq "STUDENT" } | Select-Object -First 1
    $permissions = (Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/permissions" `
        -Headers $adminHeaders).data
    $studentNoticeMenu = $permissions |
        Where-Object { $_.permissionCode -eq "menu:student:notices" } |
        Select-Object -First 1
    $originalStudentPermissions = @((Invoke-RestMethod `
        -Method Get `
        -Uri "$baseUrl/api/v1/admin/roles/$($studentRole.id)/permissions" `
        -Headers $adminHeaders).data)
    $reducedStudentPermissions = @(
        $originalStudentPermissions |
            Where-Object { $_ -ne $studentNoticeMenu.id }
    )
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/roles/$($studentRole.id)/permissions" `
        -Token $adminToken `
        -Body @{ permissionIds = $reducedStudentPermissions } | Out-Null
    $reducedStudentLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{ username = "student01"; password = "Student@123" }
    if (@($reducedStudentLogin.data.user.menus | Where-Object { $_.path -eq "/student/notices" }).Count -ne 0) {
        throw "Removing a role menu permission did not update dynamic menus."
    }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/roles/$($studentRole.id)/permissions" `
        -Token $adminToken `
        -Body @{ permissionIds = $originalStudentPermissions } | Out-Null
    $restoredStudentLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{ username = "student01"; password = "Student@123" }
    if (@($restoredStudentLogin.data.user.menus | Where-Object { $_.path -eq "/student/notices" }).Count -ne 1) {
        throw "Restoring a role menu permission did not restore dynamic menus."
    }

    $parentHomeMenu = $permissions |
        Where-Object { $_.permissionCode -eq "menu:parent:home" } |
        Select-Object -First 1
    $settingsMenu = $permissions |
        Where-Object { $_.permissionCode -eq "menu:settings" } |
        Select-Object -First 1
    $profileReadPermission = $permissions |
        Where-Object { $_.permissionCode -eq "profile:read" } |
        Select-Object -First 1
    $profileUpdatePermission = $permissions |
        Where-Object { $_.permissionCode -eq "profile:update" } |
        Select-Object -First 1
    $customRoleCode = "OBSERVER_$suffix"
    $customRole = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/roles" `
        -Token $adminToken `
        -Body @{
            roleCode = $customRoleCode
            roleName = "测试观察员$suffix"
            description = "Smoke custom role"
            baseRoleCode = "PARENT"
            status = "ENABLED"
        }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/admin/roles/$($customRole.data.id)/permissions" `
        -Token $adminToken `
        -Body @{
            permissionIds = @(
                $parentHomeMenu.id,
                $settingsMenu.id,
                $profileReadPermission.id,
                $profileUpdatePermission.id
            )
        } | Out-Null
    $customRoleUser = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/admin/users" `
        -Token $adminToken `
        -Body @{
            username = "custom_role_$suffix"
            password = "CustomPass1"
            realName = "Custom Role User"
            roleCode = $customRoleCode
        }
    $customInitialLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "custom_role_$suffix"
            password = "CustomPass1"
        }
    if (-not $customInitialLogin.data.user.mustChangePassword) {
        throw "Custom-role user was not forced to change the initial password."
    }
    Invoke-JsonPut `
        -Uri "$baseUrl/api/v1/auth/password" `
        -Token $customInitialLogin.data.token `
        -Body @{
            currentPassword = "CustomPass1"
            newPassword = "CustomPass2"
            confirmPassword = "CustomPass2"
        } | Out-Null
    $customLogin = Invoke-JsonPost `
        -Uri "$baseUrl/api/v1/auth/login" `
        -Body @{
            username = "custom_role_$suffix"
            password = "CustomPass2"
        }
    $customMenuPaths = @($customLogin.data.user.menus | Select-Object -ExpandProperty path)
    if (
        $customLogin.data.user.roles[0] -ne "PARENT" -or
        $customMenuPaths -notcontains "/parent/home" -or
        $customMenuPaths -contains "/parent/notices" -or
        $customLogin.data.user.permissions -notcontains "profile:read"
    ) {
        throw "Custom role base role or permission filtering was incorrect."
    }
    $deleteUsedRoleStatus = Get-HttpStatus {
        Invoke-Delete `
            -Uri "$baseUrl/api/v1/admin/roles/$($customRole.data.id)" `
            -Token $adminToken
    }
    if ($deleteUsedRoleStatus -ne 409) {
        throw "A custom role currently assigned to a user was deleted."
    }

    [pscustomobject]@{
        MySQL = "8.0.35 isolated instance"
        LoginRoles = "4/4 PASS"
        CurrentUser = "4/4 PASS"
        LogoutTokenRevocation = "PASS"
        RefreshTokenRotation = "PASS"
        PasswordPolicy = "PASS"
        LoginLockout = "PASS"
        DynamicMenuRBAC = "PASS"
        RegistrationAndPhoneLogin = "PASS"
        FirstLoginPasswordChange = "PASS"
        UserBatchImport = "PASS"
        CustomRoleManagement = "PASS"
        NoticeRichTextSanitization = "PASS"
        NoticeTypePinnedExpiry = "PASS"
        NoticeReminderPush = "PASS"
        NoticeWithdrawWindow = "PASS"
        InvalidPassword = "HTTP 401 PASS"
        Swagger = "/v3/api-docs PASS"
        OrganizationCRUD = "PASS"
        NoticeWorkflow = "PASS"
        NoticeScopeAuthorization = "PASS"
        NoticeGradeScope = "PASS"
        NoticeReadIdempotency = "PASS"
        AttachmentAccessControl = "PASS"
        AssignmentWorkflow = "PASS"
        AssignmentSubmission = "PASS"
        AssignmentGradingReturn = "PASS"
        AssignmentTypeAndRichText = "PASS"
        AssignmentLateSubmission = "PASS"
        AssignmentBatchGrade = "PASS"
        ParentAssignmentScope = "PASS"
        ExamAndSubjectCRUD = "PASS"
        ScoreBatchUpsert = "PASS"
        ScoreRankingAndSegments = "PASS"
        ScoreImportAndExport = "PASS"
        ScorePublishWorkflow = "PASS"
        ScoreModificationHistory = "PASS"
        ScoreRangeAuthorization = "PASS"
        ScoreReportAndParentScope = "PASS"
        AttendanceDailyRegister = "PASS"
        AttendanceSameDayAndLock = "PASS"
        AttendanceMonthlyCalendar = "PASS"
        AttendanceAlertAndLeaveSync = "PASS"
        LeaveWorkflow = "PASS"
        LeaveOverlapConcurrency = "PASS"
        HomeroomAuthorization = "PASS"
        LeaveCancelAndParentScope = "PASS"
        ParentLeaveSubmission = "PASS"
        GrowthArchiveWorkflow = "PASS"
        GrowthParentVisibility = "PASS"
        GrowthHomeroomAuthorization = "PASS"
        GrowthAttachmentControl = "PASS"
        InteractionWorkflow = "PASS"
        InteractionParticipantScope = "PASS"
        InteractionReplyLifecycle = "PASS"
        InteractionAudit = "PASS"
        MessageImageAndFileUpload = "PASS"
        ClassGroupChat = "PASS"
        AdminDashboardStatistics = "PASS"
        TeacherDashboardStatistics = "PASS"
        DashboardAuthorization = "PASS"
        OperationLogAudit = "PASS"
        OperationLogAuthorization = "PASS"
        BackupFullAndIncremental = "PASS"
        BackupDownloadAndRestoreChain = "PASS"
        BackupPreRestoreSafety = "PASS"
        DatabaseInitialization = "PASS"
        AdministratorAuthorization = "HTTP 403 for student PASS"
        DisabledAccount = "HTTP 401 PASS"
    } | Format-List
} finally {
    if ($apiProcess -and -not $apiProcess.HasExited) {
        Stop-Process -Id $apiProcess.Id -Force
        $apiProcess.WaitForExit(10000) | Out-Null
    }

    if (Test-Path -LiteralPath $mysqladmin) {
        Invoke-NativeCommand `
            -FilePath $mysqladmin `
            -Arguments @(
                "--protocol=TCP",
                "--host=127.0.0.1",
                "--port=$mysqlPort",
                "--user=root",
                "shutdown"
            ) | Out-Null
    }
    if ($mysqlProcess -and -not $mysqlProcess.HasExited) {
        $mysqlProcess.WaitForExit(10000) | Out-Null
        if (-not $mysqlProcess.HasExited) {
            Stop-Process -Id $mysqlProcess.Id -Force
        }
    }

    if (Test-Path -LiteralPath $runRoot) {
        $resolvedRunRoot = (Resolve-Path -LiteralPath $runRoot).Path
        $tempPrefix = $tempBase.TrimEnd("\") + "\"
        if (-not $resolvedRunRoot.StartsWith($tempPrefix, [StringComparison]::OrdinalIgnoreCase)) {
            throw "Refusing to remove a smoke-test directory outside the temporary directory: $resolvedRunRoot"
        }
        Remove-Item -LiteralPath $resolvedRunRoot -Recurse -Force
    }
}

