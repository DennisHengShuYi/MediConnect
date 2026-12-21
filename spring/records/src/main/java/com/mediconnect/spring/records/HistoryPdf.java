package com.mediconnect.spring.records;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mediconnect.api.dto.AllergyDto;
import com.mediconnect.api.dto.ConsultationRecordDto;
import com.mediconnect.api.dto.MedicalHistoryDto;

/**
 * Makes the PDF file of UC4.3. It writes the PDF format itself, so no library has to be added to Maven or
 * installed in Karaf. The Spring Boot and OSGi versions have the same copy of this class. It only uses the
 * standard font Helvetica, so the text must fit the Latin-1 letters. Anything else shows as "?".
 */
final class HistoryPdf {

    /** The size of an A4 page, in points. */
    private static final int PAGE_WIDTH = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN = 56;
    /** The most characters on a line of 11-point text between the margins. */
    private static final int WRAP_AT = 82;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm",
            Locale.ENGLISH);

    /** One line of text. {@code after} is the extra space below it. */
    private record Line(String text, int size, boolean bold, int after) {
    }

    /** A line and where it stands on its page. */
    private record Placed(Line line, int y) {
    }

    private HistoryPdf() {
    }

    /** The content of the PDF file for this history. */
    static byte[] create(MedicalHistoryDto history, LocalDate createdOn) {
        List<Line> lines = new ArrayList<>();
        lines.add(new Line("Medical Record", 20, true, 6));
        addWrapped(lines, "Patient: " + history.patientName(), 12, true, 0);
        addWrapped(lines, "Created on " + DATE.format(createdOn), 10, false, 10);

        lines.add(new Line("Allergies", 14, true, 4));
        if (history.allergies().isEmpty()) {
            lines.add(new Line("No allergies recorded.", 11, false, 0));
        }
        for (AllergyDto allergy : history.allergies()) {
            addWrapped(lines, "- " + allergy.name() + " (" + capitalise(allergy.severity().name()) + ")", 11, false,
                    0);
        }
        lines.add(new Line("", 11, false, 8));

        lines.add(new Line("Consultations", 14, true, 4));
        for (ConsultationRecordDto consultation : history.records()) {
            String doctor = consultation.doctorName() == null ? "Doctor not known" : consultation.doctorName();
            addWrapped(lines, DATE_TIME.format(consultation.consultedAt()) + " - " + doctor, 11, true, 0);
            addWrapped(lines, "Notes: " + consultation.notes(), 11, false, 0);
            addWrapped(lines, "Diagnosis: "
                    + (consultation.diagnosis() == null ? "not recorded yet" : consultation.diagnosis()), 11, false,
                    0);
            lines.add(new Line("", 11, false, 6));
        }
        return write(paginate(lines));
    }

    private static String capitalise(String text) {
        return text.charAt(0) + text.substring(1).toLowerCase(Locale.ROOT);
    }

    private static void addWrapped(List<Line> lines, String text, int size, boolean bold, int after) {
        List<String> parts = wrap(text);
        for (int i = 0; i < parts.size(); i++) {
            lines.add(new Line(parts.get(i), size, bold, i == parts.size() - 1 ? after : 0));
        }
    }

    /** Cuts the text into lines of at most WRAP_AT characters. A new line in the text starts a new line. */
    private static List<String> wrap(String text) {
        List<String> out = new ArrayList<>();
        for (String paragraph : text.split("\\R", -1)) {
            String clean = sanitize(paragraph).strip();
            if (clean.isEmpty()) {
                out.add("");
                continue;
            }
            StringBuilder line = new StringBuilder();
            for (String word : clean.split(" +")) {
                while (word.length() > WRAP_AT) {
                    if (line.length() > 0) {
                        out.add(line.toString());
                        line.setLength(0);
                    }
                    out.add(word.substring(0, WRAP_AT));
                    word = word.substring(WRAP_AT);
                }
                if (line.length() > 0 && line.length() + 1 + word.length() > WRAP_AT) {
                    out.add(line.toString());
                    line.setLength(0);
                }
                if (line.length() > 0) {
                    line.append(' ');
                }
                line.append(word);
            }
            if (line.length() > 0) {
                out.add(line.toString());
            }
        }
        return out;
    }

    /** Keeps what Helvetica can show, changes common typing marks, and turns the rest into "?". */
    private static String sanitize(String text) {
        StringBuilder clean = new StringBuilder(text.length());
        for (char c : text.toCharArray()) {
            if (c == '\t') {
                clean.append(' ');
            } else if ((c >= 0x20 && c <= 0x7E) || (c >= 0xA0 && c <= 0xFF)) {
                clean.append(c);
            } else if (c == '\u2018' || c == '\u2019') {
                clean.append('\'');
            } else if (c == '\u201C' || c == '\u201D') {
                clean.append('"');
            } else if (c == '\u2013' || c == '\u2014') {
                clean.append('-');
            } else {
                clean.append('?');
            }
        }
        return clean.toString();
    }

    private static List<List<Placed>> paginate(List<Line> lines) {
        List<List<Placed>> pages = new ArrayList<>();
        List<Placed> page = new ArrayList<>();
        int y = PAGE_HEIGHT - MARGIN;
        for (Line line : lines) {
            int step = line.size() + 5 + line.after();
            if (y - step < MARGIN && !page.isEmpty()) {
                pages.add(page);
                page = new ArrayList<>();
                y = PAGE_HEIGHT - MARGIN;
            }
            page.add(new Placed(line, y - line.size()));
            y -= step;
        }
        pages.add(page);
        return pages;
    }

    /**
     * Writes the objects of the file: 1 is the catalog, 2 the list of pages, 3 and 4 the two fonts, and then
     * a page and its content for each page (5 and 6, 7 and 8, and so on).
     */
    private static byte[] write(List<List<Placed>> pages) {
        int count = pages.size();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        List<Integer> offsets = new ArrayList<>();
        append(out, "%PDF-1.4\n");
        addObject(out, offsets, "<< /Type /Catalog /Pages 2 0 R >>");
        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < count; i++) {
            kids.append(i == 0 ? "" : " ").append(5 + 2 * i).append(" 0 R");
        }
        addObject(out, offsets, "<< /Type /Pages /Kids [" + kids + "] /Count " + count + " >>");
        addObject(out, offsets, "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica /Encoding /WinAnsiEncoding >>");
        addObject(out, offsets,
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold /Encoding /WinAnsiEncoding >>");
        for (int i = 0; i < count; i++) {
            addObject(out, offsets, "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH + " " + PAGE_HEIGHT
                    + "] /Resources << /Font << /F1 3 0 R /F2 4 0 R >> >> /Contents " + (6 + 2 * i) + " 0 R >>");
            String content = content(pages.get(i), i + 1, count);
            addObject(out, offsets, "<< /Length " + content.length() + " >>\nstream\n" + content + "endstream");
        }
        int xref = out.size();
        append(out, "xref\n0 " + (offsets.size() + 1) + "\n0000000000 65535 f \n");
        for (int offset : offsets) {
            append(out, String.format(Locale.ROOT, "%010d 00000 n \n", offset));
        }
        append(out, "trailer\n<< /Size " + (offsets.size() + 1) + " /Root 1 0 R >>\nstartxref\n" + xref
                + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static void addObject(ByteArrayOutputStream out, List<Integer> offsets, String body) {
        int number = offsets.size() + 1;
        offsets.add(out.size());
        append(out, number + " 0 obj\n" + body + "\nendobj\n");
    }

    /** Every character is one byte, because sanitize keeps only Latin-1. */
    private static void append(ByteArrayOutputStream out, String text) {
        out.writeBytes(text.getBytes(StandardCharsets.ISO_8859_1));
    }

    private static String content(List<Placed> page, int number, int total) {
        StringBuilder content = new StringBuilder();
        for (Placed placed : page) {
            Line line = placed.line();
            if (!line.text().isEmpty()) {
                text(content, line.bold() ? "F2" : "F1", line.size(), placed.y(), line.text());
            }
        }
        text(content, "F1", 9, 30, "Page " + number + " of " + total);
        return content.toString();
    }

    private static void text(StringBuilder content, String font, int size, int y, String text) {
        content.append("BT /").append(font).append(' ').append(size).append(" Tf ").append(MARGIN).append(' ')
                .append(y).append(" Td (").append(escape(text)).append(") Tj ET\n");
    }

    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }
}
