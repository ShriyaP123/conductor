package com.conductor.document;

import java.io.IOException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;

/** Reads the text out of a PDF so an agent can summarize or explain it. */
public class PdfTextExtractor {

    /** What was read. truncated = the PDF had more text than maxChars, so only the start was kept. */
    public record Extracted(int pages, String text, boolean truncated) {}

    /** Thrown for a file that is not a readable PDF; the message is safe to show to the user. */
    public static class PdfException extends RuntimeException {
        public PdfException(String message) { super(message); }
    }

    private final int maxChars;

    public PdfTextExtractor(int maxChars) { this.maxChars = maxChars; }

    public Extracted extract(byte[] bytes) {
        if (bytes == null || bytes.length < 5 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F') {
            throw new PdfException("That file is not a PDF.");
        }
        try (PDDocument doc = Loader.loadPDF(bytes)) {
            if (doc.isEncrypted()) throw new PdfException("This PDF is password-protected. Remove the password and try again.");
            String text = new PDFTextStripper().getText(doc).replace("\r\n", "\n").trim();
            if (text.isEmpty()) {
                throw new PdfException("No readable text was found. A scanned PDF (images of pages) is not supported.");
            }
            boolean truncated = text.length() > maxChars;
            return new Extracted(doc.getNumberOfPages(), truncated ? text.substring(0, maxChars) : text, truncated);
        } catch (IOException e) {
            throw new PdfException("The PDF could not be read: " + e.getMessage());
        }
    }
}
