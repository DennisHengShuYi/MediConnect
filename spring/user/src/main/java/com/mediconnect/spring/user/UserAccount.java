package com.mediconnect.spring.user;

import java.time.LocalDate;
import java.time.LocalDateTime;

import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;

import lombok.Getter;
import lombok.Setter;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/**
 * The table user_account. The OSGi version uses the same table, so change UserTables there too.
 *
 * <p>VARCHAR, because Hibernate would otherwise use a type that only MySQL has for each enum.
 */
@Entity
@Getter
@Setter
class UserAccount {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = AccountRules.NAME_LENGTH)
    private String name;

    @Column(nullable = false, unique = true, length = AccountRules.EMAIL_LENGTH)
    private String email;

    /** Empty until a doctor who was added by an admin opens the set-password link. */
    @Column(length = 60)
    private String passwordHash;

    @Column(nullable = false, length = 10)
    private String contactNumber;

    @Column(length = AccountRules.ADDRESS_LENGTH)
    private String address;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private Role role;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(nullable = false, length = 20)
    private AccountStatus status;

    private LocalDate dateOfBirth;

    @Enumerated(EnumType.STRING)
    @JdbcTypeCode(SqlTypes.VARCHAR)
    @Column(length = 10)
    private Gender gender;

    /** What a doctor enters when registering. After approval, the Doctor module has its own copy. */
    @Column(length = AccountRules.SPECIALIZATION_LENGTH)
    private String specialization;

    @Column(length = AccountRules.QUALIFICATION_LENGTH)
    private String qualification;

    @Column(length = AccountRules.LICENCE_LENGTH)
    private String licenceNumber;

    @Column(length = AccountRules.REASON_LENGTH)
    private String rejectionReason;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    UserDto toDto() {
        return new UserDto(id, name, email, contactNumber, address, role, status, dateOfBirth, gender);
    }

    PendingDoctorDto toPendingDoctorDto() {
        return new PendingDoctorDto(id, name, email, specialization, qualification, licenceNumber);
    }
}
