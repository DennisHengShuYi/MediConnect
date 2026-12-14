package com.mediconnect.osgi.user;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;

import com.mediconnect.api.dto.AccountStatus;
import com.mediconnect.api.dto.Gender;
import com.mediconnect.api.dto.PendingDoctorDto;
import com.mediconnect.api.dto.Role;
import com.mediconnect.api.dto.UserDto;

/** One row of the table user_account. The ID is null until the account is saved. */
record Account(Long id, String name, String email, String passwordHash, String contactNumber, String address,
        Role role, AccountStatus status, LocalDate dateOfBirth, Gender gender, String specialization,
        String qualification, String licenceNumber, LocalDateTime createdAt) {

    static Account fromRow(ResultSet row) throws SQLException {
        String gender = row.getString("gender");
        return new Account(row.getLong("id"), row.getString("name"), row.getString("email"),
                row.getString("password_hash"), row.getString("contact_number"), row.getString("address"),
                Role.valueOf(row.getString("role")), AccountStatus.valueOf(row.getString("status")),
                row.getObject("date_of_birth", LocalDate.class), gender == null ? null : Gender.valueOf(gender),
                row.getString("specialization"), row.getString("qualification"), row.getString("licence_number"),
                row.getObject("created_at", LocalDateTime.class));
    }

    UserDto toDto() {
        return new UserDto(id, name, email, contactNumber, address, role, status, dateOfBirth, gender);
    }

    PendingDoctorDto toPendingDoctorDto() {
        return new PendingDoctorDto(id, name, email, specialization, qualification, licenceNumber);
    }
}
