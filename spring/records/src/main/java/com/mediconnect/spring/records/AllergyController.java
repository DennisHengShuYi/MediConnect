package com.mediconnect.spring.records;

import java.util.List;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergyRequest;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The allergies of the patient who is signed in. Every method first checks who is asking. */
@RestController
@RequestMapping("/api/allergies")
class AllergyController {

    private final IMedicalRecordService records;
    private final IAuthService auth;

    AllergyController(IMedicalRecordService records, IAuthService auth) {
        this.records = records;
        this.auth = auth;
    }

    /** UC4.1. */
    @GetMapping
    List<AllergyDto> myAllergies(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return records.getAllergies(requirePatient(header).userId());
    }

    /** UC4.1. The patient comes from the token, so nobody can add an allergy to someone else. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    AllergyDto addAllergy(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody AllergyRequest request) {
        return records.addAllergy(requirePatient(header).userId(), request);
    }

    /** UC4.1 alternative flow. */
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void removeAllergy(@RequestHeader(HttpHeaders.AUTHORIZATION) String header, @PathVariable Long id) {
        records.removeAllergy(requirePatient(header).userId(), id);
    }

    private CurrentUser requirePatient(String header) {
        return auth.requireRole(BearerTokens.fromHeader(header), Role.PATIENT);
    }
}
