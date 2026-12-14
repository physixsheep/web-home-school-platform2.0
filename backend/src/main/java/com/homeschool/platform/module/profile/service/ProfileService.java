package com.homeschool.platform.module.profile.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.homeschool.platform.common.constant.RoleCodes;
import com.homeschool.platform.common.exception.BusinessException;
import com.homeschool.platform.module.organization.entity.Parent;
import com.homeschool.platform.module.organization.entity.Student;
import com.homeschool.platform.module.organization.entity.Teacher;
import com.homeschool.platform.module.organization.mapper.ParentMapper;
import com.homeschool.platform.module.organization.mapper.StudentMapper;
import com.homeschool.platform.module.organization.mapper.TeacherMapper;
import com.homeschool.platform.module.profile.dto.ProfileUpdateRequest;
import com.homeschool.platform.module.profile.vo.MyProfileVO;
import com.homeschool.platform.module.user.entity.SysUser;
import com.homeschool.platform.module.user.mapper.SysUserMapper;
import com.homeschool.platform.security.UserPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
public class ProfileService {

    private final SysUserMapper userMapper;
    private final TeacherMapper teacherMapper;
    private final StudentMapper studentMapper;
    private final ParentMapper parentMapper;

    public ProfileService(
            SysUserMapper userMapper,
            TeacherMapper teacherMapper,
            StudentMapper studentMapper,
            ParentMapper parentMapper) {
        this.userMapper = userMapper;
        this.teacherMapper = teacherMapper;
        this.studentMapper = studentMapper;
        this.parentMapper = parentMapper;
    }

    @Transactional(readOnly = true)
    public MyProfileVO currentProfile(UserPrincipal principal) {
        SysUser user = requireUser(principal);
        String roleCode = primaryRole(user.getId());
        MyProfileVO profile = baseProfile(user, roleCode);

        if (RoleCodes.TEACHER.equals(roleCode)) {
            Teacher teacher = findTeacher(user.getId());
            if (teacher != null) {
                profile.setGender(teacher.getGender());
                profile.setTitle(teacher.getTitle());
                profile.setSpecialty(teacher.getSpecialty());
                profile.setOfficePhone(teacher.getOfficePhone());
            }
        } else if (RoleCodes.STUDENT.equals(roleCode)) {
            Student student = findStudent(user.getId());
            if (student != null) {
                profile.setGender(student.getGender());
                profile.setBirthDate(student.getBirthDate());
                profile.setEnrollmentDate(student.getEnrollmentDate());
            }
        } else if (RoleCodes.PARENT.equals(roleCode)) {
            Parent parent = findParent(user.getId());
            if (parent != null) {
                profile.setGender(parent.getGender());
                profile.setOccupation(parent.getOccupation());
                profile.setEmergencyContact(parent.getEmergencyContact());
            }
        }
        return profile;
    }

    @Transactional
    public MyProfileVO updateProfile(
            UserPrincipal principal,
            ProfileUpdateRequest request) {
        validateGender(request.gender());
        SysUser user = requireUser(principal);
        String phone = trimToNull(request.phone());
        if (phone != null) {
            Long duplicateCount = userMapper.selectCount(
                    Wrappers.<SysUser>lambdaQuery()
                            .eq(SysUser::getPhone, phone)
                            .ne(SysUser::getId, user.getId()));
            if (duplicateCount > 0) {
                throw new BusinessException(409, "手机号已被其他账号使用");
            }
        }

        user.setPhone(phone);
        user.setEmail(trimToNull(request.email()));
        userMapper.updateContactInfo(
                user.getId(),
                request.realName().trim(),
                phone,
                trimToNull(request.email()));

        String roleCode = primaryRole(user.getId());
        if (RoleCodes.TEACHER.equals(roleCode)) {
            Teacher teacher = requireTeacher(user.getId());
            teacherMapper.updatePersonalProfile(
                    user.getId(),
                    trimToNull(request.gender()),
                    teacher.getTitle(),
                    teacher.getSpecialty(),
                    teacher.getOfficePhone());
        } else if (RoleCodes.STUDENT.equals(roleCode)) {
            Student student = requireStudent(user.getId());
            studentMapper.updatePersonalProfile(
                    user.getId(),
                    trimToNull(request.gender()),
                    student.getBirthDate(),
                    student.getEnrollmentDate());
        } else if (RoleCodes.PARENT.equals(roleCode)) {
            Parent parent = requireParent(user.getId());
            parentMapper.updatePersonalProfile(
                    user.getId(),
                    trimToNull(request.gender()),
                    parent.getOccupation(),
                    parent.getEmergencyContact());
        }
        return currentProfile(principal);
    }

    private SysUser requireUser(UserPrincipal principal) {
        if (principal == null) {
            throw new BusinessException(401, "登录状态无效");
        }
        SysUser user = userMapper.selectById(principal.getUserId());
        if (user == null || !"ENABLED".equals(user.getStatus())) {
            throw new BusinessException(401, "账号不存在或已停用");
        }
        return user;
    }

    private String primaryRole(Long userId) {
        List<String> roles = userMapper.selectRoleCodesByUserId(userId);
        return roles.isEmpty() ? "" : roles.get(0);
    }

    private MyProfileVO baseProfile(SysUser user, String roleCode) {
        MyProfileVO profile = new MyProfileVO();
        profile.setUserId(user.getId());
        profile.setUsername(user.getUsername());
        profile.setRealName(user.getRealName());
        profile.setRoleCode(roleCode);
        profile.setPhone(user.getPhone());
        profile.setEmail(user.getEmail());
        return profile;
    }

    private Teacher findTeacher(Long userId) {
        return teacherMapper.selectOne(
                Wrappers.<Teacher>lambdaQuery().eq(Teacher::getUserId, userId));
    }

    private Student findStudent(Long userId) {
        return studentMapper.selectOne(
                Wrappers.<Student>lambdaQuery().eq(Student::getUserId, userId));
    }

    private Parent findParent(Long userId) {
        return parentMapper.selectOne(
                Wrappers.<Parent>lambdaQuery().eq(Parent::getUserId, userId));
    }

    private Teacher requireTeacher(Long userId) {
        Teacher teacher = findTeacher(userId);
        if (teacher == null) {
            throw new BusinessException(404, "教师档案不存在");
        }
        return teacher;
    }

    private Student requireStudent(Long userId) {
        Student student = findStudent(userId);
        if (student == null) {
            throw new BusinessException(404, "学生档案不存在");
        }
        return student;
    }

    private Parent requireParent(Long userId) {
        Parent parent = findParent(userId);
        if (parent == null) {
            throw new BusinessException(404, "家长档案不存在");
        }
        return parent;
    }

    private void validateGender(String gender) {
        if (StringUtils.hasText(gender)
                && !"MALE".equals(gender)
                && !"FEMALE".equals(gender)) {
            throw new BusinessException("性别值不正确");
        }
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }
}
