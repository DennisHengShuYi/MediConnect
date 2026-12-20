package com.mediconnect.spring.records;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.Role;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** The consultation records. Every method first checks who is asking. */
@RestController
@RequestMapping("/api/records")
class RecordController {

    private final IMedicalRecordService records;
    private final IAuthService auth;

    RecordController(IMedicalRecordService records, IAuthService auth) {
        this.records = records;
        this.auth = auth;
    }

    /** UC4.4. The doctor comes from the token, so nobody can add notes as someone else. */
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    ConsultationRecordDto addNotes(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @RequestBody AddNotesRequest request) {
        return records.addNotes(requireDoctor(header).userId(), request.appointmentId(), request.notes());
    }

    /** UC4.4 alternative flow. */
    @PutMapping("/{id}/notes")
    ConsultationRecordDto updateNotes(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @PathVariable Long id, @RequestBody NotesRequest request) {
        return records.updateNotes(requireDoctor(header).userId(), id, request.notes());
    }

    private CurrentUser requireDoctor(String header) {
        return auth.requireRole(BearerTokens.fromHeader(header), Role.DOCTOR);
    }
}
