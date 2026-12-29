package com.mediconnect.spring.records;

import com.mediconnect.api.IAuthService;
import com.mediconnect.api.IMedicalRecordService;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.CurrentUser;
import com.mediconnect.api.dto.MedicalHistoryDto;
import com.mediconnect.api.dto.Role;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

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

    /** UC4.2. A patient reads their own allergies and records, newest first. */
    @GetMapping("/me")
    MedicalHistoryDto myHistory(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        return records.getOwnHistory(requirePatient(header).userId());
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

    private CurrentUser requirePatient(String header) {
        return auth.requireRole(BearerTokens.fromHeader(header), Role.PATIENT);
    }

    private CurrentUser requireDoctor(String header) {
        return auth.requireRole(BearerTokens.fromHeader(header), Role.DOCTOR);
    }

        record DiagnosisRequest(String diagnosis) {
    }

    /** UC4.5. Only the treating doctor from the token can record diagnosis. */
    @PutMapping("/{id}/diagnosis")
    ConsultationRecordDto recordDiagnosis(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @PathVariable Long id, @RequestBody DiagnosisRequest request) {
        return records.recordDiagnosis(requireDoctor(header).userId(), id,
                request == null ? null : request.diagnosis());
    }

    /** UC4.6. Only a doctor who has an appointment with this patient can read their history. */
    @GetMapping("/patient/{patientId}")
    MedicalHistoryDto patientHistory(@RequestHeader(HttpHeaders.AUTHORIZATION) String header,
            @PathVariable Long patientId) {
        return records.getPatientHistory(requireDoctor(header).userId(), patientId);
    }

        /** UC4.3. A patient downloads their own record as a PDF file. */
    @GetMapping("/me/pdf")
    ResponseEntity<byte[]> myHistoryAsPdf(@RequestHeader(HttpHeaders.AUTHORIZATION) String header) {
        byte[] pdf = records.exportHistoryAsPdf(requirePatient(header).userId());
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"medical-record.pdf\"")
                .body(pdf);
    }

}
