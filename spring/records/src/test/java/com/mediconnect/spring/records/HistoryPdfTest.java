package com.mediconnect.spring.records;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.AllergySeverity;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.MedicalHistoryDto;

import org.junit.jupiter.api.Test;

/** Checks the PDF file itself. The text is not compressed, so the tests can look for it in the bytes. */
class HistoryPdfTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 21);
    private static final List<AllergyDto> PENICILLIN = List.of(new AllergyDto(1L, "Penicillin", AllergySeverity.SEVERE));

    private static ConsultationRecordDto visit(long id, String notes, String diagnosis) {
        return new ConsultationRecordDto(id, 100 + id, 7L, "Dr Test", LocalDateTime.of(2026, 12, 1, 10, 30)
                .plusDays(id), notes, diagnosis);
    }

    private static String pdf(String patientName, List<AllergyDto> allergies, List<ConsultationRecordDto> records) {
        return new String(HistoryPdf.create(new MedicalHistoryDto(20L, patientName, allergies, records), TODAY),
                StandardCharsets.ISO_8859_1);
    }

    private static int countOf(String text, String part) {
        int count = 0;
        for (int at = text.indexOf(part); at >= 0; at = text.indexOf(part, at + part.length())) {
            count++;
        }
        return count;
    }

    @Test
    void isAPdfFile() {
        String pdf = pdf("Test Patient", PENICILLIN, List.of(visit(1, "Rest", "Flu")));

        assertTrue(pdf.startsWith("%PDF-1.4\n"));
        assertTrue(pdf.endsWith("%%EOF\n"));
    }

    @Test
    void showsThePatientTheAllergiesAndTheConsultations() {
        String pdf = pdf("Test Patient", PENICILLIN,
                List.of(visit(1, "Rest and fluids", "Viral pharyngitis"), visit(2, "Cough", null)));

        assertTrue(pdf.contains("(Medical Record)"));
        assertTrue(pdf.contains("(Patient: Test Patient)"));
        assertTrue(pdf.contains("(Created on 21 Dec 2026)"));
        assertTrue(pdf.contains("(- Penicillin \\(Severe\\))"), "the brackets are escaped");
        assertTrue(pdf.contains("(2 Dec 2026, 10:30 - Dr Test)"));
        assertTrue(pdf.contains("(Notes: Rest and fluids)"));
        assertTrue(pdf.contains("(Diagnosis: Viral pharyngitis)"));
        assertTrue(pdf.contains("(Diagnosis: not recorded yet)"));
    }

    @Test
    void saysWhenThereAreNoAllergies() {
        assertTrue(pdf("Test Patient", List.of(), List.of(visit(1, "Rest", null))).contains("(No allergies recorded.)"));
    }

    @Test
    void escapesBracketsAndBackslashes() {
        String pdf = pdf("Test Patient", List.of(), List.of(visit(1, "Take (twice) a day \\ night", null)));

        assertTrue(pdf.contains("(Notes: Take \\(twice\\) a day \\\\ night)"), pdf);
    }

    @Test
    void replacesCharactersTheFontCannotShow() {
        String pdf = pdf("Zo\u00eb \u738b", List.of(), List.of(visit(1, "\u201cHi\u201d it\u2019s \u2013 fine", null)));

        assertTrue(pdf.contains("(Patient: Zo\u00eb ?)"), "Latin-1 letters stay, and others become ?");
        assertTrue(pdf.contains("(Notes: \"Hi\" it's - fine)"));
    }

    @Test
    void keepsEveryWordWhenLongNotesAreWrapped() {
        String notes = "word ".repeat(200).strip();

        String pdf = pdf("Test Patient", List.of(), List.of(visit(1, notes, null)));

        assertEquals(200, countOf(pdf, "word"));
        assertFalse(pdf.contains("(Notes: " + notes + ")"), "the notes are cut into several lines");
    }

    @Test
    void cutsAWordThatIsLongerThanALine() {
        String pdf = pdf("Test Patient", List.of(), List.of(visit(1, "x".repeat(300), null)));

        assertTrue(pdf.contains("x".repeat(82)));
        assertFalse(pdf.contains("x".repeat(83)));
        int baseline = countOf(pdf("Test Patient", List.of(), List.of(visit(1, "", null))), "x");
        assertEquals(baseline + 300, countOf(pdf, "x"));

    }

    @Test
    void manyConsultationsNeedMorePages() {
        List<ConsultationRecordDto> records = new ArrayList<>();
        for (int i = 1; i <= 60; i++) {
            records.add(visit(i, "Notes of visit " + i + ".\nSecond line.\nThird line.", "Diagnosis " + i));
        }

        String pdf = pdf("Test Patient", PENICILLIN, records);

        Matcher count = Pattern.compile("/Count (\\d+)").matcher(pdf);
        assertTrue(count.find());
        int pages = Integer.parseInt(count.group(1));
        assertTrue(pages > 1, "pages: " + pages);
        assertEquals(pages, countOf(pdf, "/Type /Page /Parent"));
        assertTrue(pdf.contains("(Page 1 of " + pages + ")"));
        assertTrue(pdf.contains("(Page " + pages + " of " + pages + ")"));
        assertEquals(60, countOf(pdf, "(Diagnosis: Diagnosis "), "every visit is on a page");
    }

    @Test
    void theFileStructureIsValid() {
        String pdf = pdf("Test Patient", PENICILLIN, List.of(visit(1, "Rest", "Flu"), visit(2, "Cough", null)));

        int startxref = pdf.lastIndexOf("startxref\n");
        int xrefOffset = Integer.parseInt(pdf.substring(startxref + 10, pdf.indexOf('\n', startxref + 10)));
        assertTrue(pdf.startsWith("xref\n", xrefOffset), "startxref points at the table");

        String[] table = pdf.substring(xrefOffset).split("\n");
        int objects = Integer.parseInt(table[1].split(" ")[1]);
        assertTrue(objects >= 7, "catalog, pages, 2 fonts, a page and its content: " + objects);
        for (int i = 1; i < objects; i++) {
            int offset = Integer.parseInt(table[2 + i].substring(0, 10));
            assertTrue(pdf.startsWith(i + " 0 obj", offset), "object " + i + " is where the table says");
        }
    }
}
