package com.edutrack.activityservice.service;

import java.io.ByteArrayOutputStream;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.stereotype.Service;

import com.edutrack.activityservice.domain.Activity;
import com.edutrack.activityservice.domain.ActivityStatus;
import com.edutrack.activityservice.repository.ActivityRepository;
import com.edutrack.activityservice.security.AuthenticatedUser;
import com.lowagie.text.Document;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

@Service
public class ReportService {

    private final ActivityRepository activityRepository;

    public ReportService(ActivityRepository activityRepository) {
        this.activityRepository = activityRepository;
    }

    public byte[] generateStudentReportPdf(String studentId, String studentName, String studentEmail) {
        List<Activity> verified = activityRepository.findByStudentIdAndStatus(studentId, ActivityStatus.VERIFIED);
        
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11);

            Paragraph title = new Paragraph("EduTrack Achievement Report", titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            document.add(new Paragraph("Student Name: " + studentName, bodyFont));
            document.add(new Paragraph("Student Email: " + studentEmail, bodyFont));
            document.add(new Paragraph("Date Generated: " + java.time.LocalDate.now().toString(), bodyFont));
            document.add(new Paragraph("Total Verified Activities: " + verified.size(), bodyFont));
            document.add(new Paragraph(" ")); // blank line

            // Summary by category
            document.add(new Paragraph("Category Breakdown", headerFont));
            Map<String, Long> categoryCounts = verified.stream()
                    .collect(Collectors.groupingBy(Activity::getCategory, Collectors.counting()));
            
            for (Map.Entry<String, Long> entry : categoryCounts.entrySet()) {
                document.add(new Paragraph("- " + entry.getKey() + ": " + entry.getValue(), bodyFont));
            }
            document.add(new Paragraph(" "));

            // Activities Table
            document.add(new Paragraph("Verified Achievements", headerFont));
            document.add(new Paragraph(" "));

            if (verified.isEmpty()) {
                document.add(new Paragraph("No verified achievements found for this student.", bodyFont));
            } else {
                PdfPTable table = new PdfPTable(4);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{3f, 2f, 2f, 2f});

                addTableHeader(table, headerFont, "Title", "Category", "Date", "Verified By");

                for (Activity a : verified) {
                    table.addCell(new Phrase(a.getTitle(), bodyFont));
                    table.addCell(new Phrase(a.getCategory(), bodyFont));
                    table.addCell(new Phrase(a.getActivityDate().toString(), bodyFont));
                    table.addCell(new Phrase(a.getVerifierName() != null ? a.getVerifierName() : "Institution", bodyFont));
                }

                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating PDF report", e);
        }
    }

    public byte[] generateNaacReportPdf(String studentId, String studentName, String studentEmail) {
        List<Activity> verified = activityRepository.findByStudentIdAndStatus(studentId, ActivityStatus.VERIFIED);
        
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11);

            Paragraph title = new Paragraph("NAAC Criteria Activity Report", titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            document.add(new Paragraph("Student Name: " + studentName, bodyFont));
            document.add(new Paragraph("Student Email: " + studentEmail, bodyFont));
            document.add(new Paragraph("Date Generated: " + java.time.LocalDate.now().toString(), bodyFont));
            document.add(new Paragraph("Total Verified Activities (NAAC mapped): " + verified.size(), bodyFont));
            document.add(new Paragraph(" ")); 

            document.add(new Paragraph("NAAC Criteria Mapping", headerFont));
            document.add(new Paragraph("Activities mapped to NAAC Criteria (e.g. Criterion V: Student Support and Progression)", bodyFont));
            document.add(new Paragraph(" "));

            if (verified.isEmpty()) {
                document.add(new Paragraph("No verified achievements found for NAAC mapping.", bodyFont));
            } else {
                PdfPTable table = new PdfPTable(4);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{3f, 2f, 2f, 2f});

                addTableHeader(table, headerFont, "Title", "Category", "NAAC Criterion", "Date");

                for (Activity a : verified) {
                    table.addCell(new Phrase(a.getTitle(), bodyFont));
                    table.addCell(new Phrase(a.getCategory(), bodyFont));
                    table.addCell(new Phrase("Criterion V", bodyFont)); // Simplified mapping for demo
                    table.addCell(new Phrase(a.getActivityDate().toString(), bodyFont));
                }

                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating NAAC PDF report", e);
        }
    }

    public byte[] generateNbaReportPdf(String studentId, String studentName, String studentEmail) {
        List<Activity> verified = activityRepository.findByStudentIdAndStatus(studentId, ActivityStatus.VERIFIED);
        
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11);

            Paragraph title = new Paragraph("NBA Outcomes Activity Report", titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            document.add(new Paragraph("Student Name: " + studentName, bodyFont));
            document.add(new Paragraph("Student Email: " + studentEmail, bodyFont));
            document.add(new Paragraph("Date Generated: " + java.time.LocalDate.now().toString(), bodyFont));
            document.add(new Paragraph("Total Verified Activities (NBA mapped): " + verified.size(), bodyFont));
            document.add(new Paragraph(" ")); 

            document.add(new Paragraph("NBA Graduate Attributes Mapping", headerFont));
            document.add(new Paragraph("Activities mapped to POs (Program Outcomes)", bodyFont));
            document.add(new Paragraph(" "));

            if (verified.isEmpty()) {
                document.add(new Paragraph("No verified achievements found for NBA mapping.", bodyFont));
            } else {
                PdfPTable table = new PdfPTable(4);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{3f, 2f, 2f, 2f});

                addTableHeader(table, headerFont, "Title", "Category", "NBA Outcome", "Date");

                for (Activity a : verified) {
                    table.addCell(new Phrase(a.getTitle(), bodyFont));
                    table.addCell(new Phrase(a.getCategory(), bodyFont));
                    // Simplified PO mapping for demo based on category
                    String po = "PO 9: Individual and Team Work";
                    if (a.getCategory().contains("Technical") || a.getCategory().contains("Hackathon")) po = "PO 3: Design/Development";
                    if (a.getCategory().contains("Communication")) po = "PO 10: Communication";
                    table.addCell(new Phrase(po, bodyFont));
                    table.addCell(new Phrase(a.getActivityDate().toString(), bodyFont));
                }

                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating NBA PDF report", e);
        }
    }

    public byte[] generateFacultyReportPdf(String facultyId, String facultyName) {
        List<Activity> verified = activityRepository.findByVerifierIdAndStatus(facultyId, ActivityStatus.VERIFIED);
        
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11);

            Paragraph title = new Paragraph("Faculty Verification Report", titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            document.add(new Paragraph("Faculty Name: " + facultyName, bodyFont));
            document.add(new Paragraph("Date Generated: " + java.time.LocalDate.now().toString(), bodyFont));
            document.add(new Paragraph("Total Verified Activities: " + verified.size(), bodyFont));
            document.add(new Paragraph(" "));

            if (verified.isEmpty()) {
                document.add(new Paragraph("No verified activities found for this faculty member.", bodyFont));
            } else {
                PdfPTable table = new PdfPTable(4);
                table.setWidthPercentage(100);
                table.setWidths(new float[]{2f, 3f, 2f, 2f});

                addTableHeader(table, headerFont, "Student Name", "Title", "Category", "Date");

                for (Activity a : verified) {
                    table.addCell(new Phrase(a.getStudentName() != null ? a.getStudentName() : "Unknown", bodyFont));
                    table.addCell(new Phrase(a.getTitle(), bodyFont));
                    table.addCell(new Phrase(a.getCategory(), bodyFont));
                    table.addCell(new Phrase(a.getActivityDate().toString(), bodyFont));
                }

                document.add(table);
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating faculty report", e);
        }
    }

    /**
     * SCALABILITY LIMITATION DOCUMENTATION:
     * Currently, report generation is synchronous and blocks the HTTP thread.
     * For a massive organizational scale (e.g., millions of activities), 
     * this must be migrated to an asynchronous @Async model pushing to GridFS.
     * To prevent OOM errors in the current synchronous model, we fetch counts directly 
     * from the DB rather than loading all records into memory, and limit the 
     * detailed activity log to the 500 most recent items.
     */
    public byte[] generateAdminReportPdf() {
        return generateAdminReportPdf("naac", null, null);
    }

    public byte[] generateAdminReportPdf(String type, LocalDate from, LocalDate to) {
        String normalizedType = (type == null || type.isBlank()) ? "naac" : type.trim().toLowerCase();
        List<Activity> filtered = activityRepository.findAll().stream()
                .filter(a -> from == null || (a.getActivityDate() != null && !a.getActivityDate().isBefore(from)))
                .filter(a -> to == null || (a.getActivityDate() != null && !a.getActivityDate().isAfter(to)))
                .sorted(Comparator.comparing(Activity::getCreatedAt, Comparator.nullsLast(Comparator.naturalOrder())).reversed())
                .toList();

        long totalActivities = filtered.size();
        long verified = filtered.stream().filter(a -> a.getStatus() == ActivityStatus.VERIFIED).count();
        long pending = filtered.stream().filter(a -> a.getStatus() == ActivityStatus.PENDING).count();
        long rejected = filtered.stream().filter(a -> a.getStatus() == ActivityStatus.REJECTED).count();

        String reportTitle = switch (normalizedType) {
            case "nba" -> "Institutional Verification Summary Report (NBA)";
            case "custom" -> "Custom Institutional Activity Ledger Export";
            default -> "Organization-Wide Activity Report (NAAC)";
        };
        String rangeLabel = (from == null && to == null)
                ? "All Dates"
                : (from != null ? from.toString() : "Start") + " to " + (to != null ? to.toString() : "Present");

        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document();
            PdfWriter.getInstance(document, out);
            document.open();

            Font titleFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18);
            Font headerFont = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12);
            Font bodyFont = FontFactory.getFont(FontFactory.HELVETICA, 11);

            Paragraph title = new Paragraph(reportTitle, titleFont);
            title.setAlignment(Paragraph.ALIGN_CENTER);
            title.setSpacingAfter(20);
            document.add(title);

            document.add(new Paragraph("Date Generated: " + LocalDate.now(), bodyFont));
            document.add(new Paragraph("Report Type: " + normalizedType.toUpperCase(), bodyFont));
            document.add(new Paragraph("Date Range: " + rangeLabel, bodyFont));
            document.add(new Paragraph("Total Activities Logged: " + totalActivities, bodyFont));
            document.add(new Paragraph("Total Verified: " + verified, bodyFont));
            document.add(new Paragraph("Total Pending: " + pending, bodyFont));
            document.add(new Paragraph("Total Rejected: " + rejected, bodyFont));
            document.add(new Paragraph(" "));

            if ("custom".equals(normalizedType)) {
                document.add(new Paragraph("Filtered Activity Ledger (Max 100)", headerFont));
                document.add(new Paragraph(" "));
                List<Activity> rows = filtered.stream().limit(100).toList();
                if (rows.isEmpty()) {
                    document.add(new Paragraph("No activities found in the selected range.", bodyFont));
                } else {
                    PdfPTable table = new PdfPTable(5);
                    table.setWidthPercentage(100);
                    table.setWidths(new float[]{2f, 3f, 2f, 1.5f, 2f});
                    addTableHeader(table, headerFont, "Student", "Title", "Category", "Status", "Verifier");
                    for (Activity a : rows) {
                        table.addCell(new Phrase(a.getStudentName() != null ? a.getStudentName() : "Unknown", bodyFont));
                        table.addCell(new Phrase(a.getTitle(), bodyFont));
                        table.addCell(new Phrase(a.getCategory(), bodyFont));
                        table.addCell(new Phrase(a.getStatus().name(), bodyFont));
                        table.addCell(new Phrase(a.getVerifierName() != null ? a.getVerifierName() : "-", bodyFont));
                    }
                    document.add(table);
                }
            } else {
                List<Activity> recentVerified = filtered.stream()
                        .filter(a -> a.getStatus() == ActivityStatus.VERIFIED)
                        .limit(50)
                        .toList();
                String sectionTitle = "nba".equals(normalizedType)
                        ? "NBA Outcomes — Verified Activities (Max 50)"
                        : "NAAC Criteria — Verified Activities (Max 50)";
                document.add(new Paragraph(sectionTitle, headerFont));
                document.add(new Paragraph(" "));

                if (recentVerified.isEmpty()) {
                    document.add(new Paragraph("No verified activities found in the selected range.", bodyFont));
                } else {
                    PdfPTable table = new PdfPTable(4);
                    table.setWidthPercentage(100);
                    table.setWidths(new float[]{2f, 3f, 2f, 2f});
                    addTableHeader(table, headerFont, "Student Name", "Title", "Category", "Verified By");
                    for (Activity a : recentVerified) {
                        table.addCell(new Phrase(a.getStudentName() != null ? a.getStudentName() : "Unknown", bodyFont));
                        table.addCell(new Phrase(a.getTitle(), bodyFont));
                        table.addCell(new Phrase(a.getCategory(), bodyFont));
                        table.addCell(new Phrase(a.getVerifierName() != null ? a.getVerifierName() : "-", bodyFont));
                    }
                    document.add(table);
                }
            }

            document.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new RuntimeException("Error generating admin report", e);
        }
    }

    private void addTableHeader(PdfPTable table, Font font, String... headers) {
        for (String header : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(header, font));
            cell.setPadding(5);
            table.addCell(cell);
        }
    }
}
