package com.homeschool.platform.module.profile.vo;

import lombok.Data;

import java.time.LocalDate;

@Data
public class MyProfileVO {

    private Long userId;
    private String username;
    private String realName;
    private String roleCode;
    private String phone;
    private String email;
    private String gender;
    private String title;
    private String specialty;
    private String officePhone;
    private LocalDate birthDate;
    private LocalDate enrollmentDate;
    private String occupation;
    private String emergencyContact;
}
