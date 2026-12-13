package com.conductor.document;

import static org.junit.jupiter.api.Assertions.*;

import com.conductor.agent.AgentFactory;
import com.conductor.core.Orchestrator;
import com.conductor.event.EventBus;
import com.conductor.llm.LLMResponse;
import java.io.ByteArrayOutputStream;
import java.util.ArrayList;
import java.util.List;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;

class PdfTextExtractorTest {

    private static byte[] pdf(String... pageTexts) throws Exception {
        try (PDDocument doc = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            for (String t : pageTexts) {
                PDPage page = new PDPage();
                doc.addPage(page);
                if (t.isEmpty()) continue;
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    cs.beginText();
                    cs.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                    cs.newLineAtOffset(50, 700);
                    cs.showText(t);
                    cs.endText();
                }
            }
            doc.save(out);
            return out.toByteArray();
        }
    }

    @Test
    void readsTextAndPageCount() throws Exception {
        var out = new PdfTextExtractor(10_000).extract(pdf("Hello conductor", "Second page"));
        assertEquals(2, out.pages());
        assertTrue(out.text().contains("Hello conductor") && out.text().contains("Second page"));
        assertFalse(out.truncated());
    }

    @Test
    void longTextIsCutAndFlagged() throws Exception {
        var out = new PdfTextExtractor(10).extract(pdf("This sentence is longer than ten characters"));
        assertEquals(10, out.text().length());
        assertTrue(out.truncated());
    }

    @Test
    void rejectsNonPdfAndImageOnlyFiles() throws Exception {
        var x = new PdfTextExtractor(1000);
        assertThrows(PdfTextExtractor.PdfException.class, () -> x.extract("not a pdf".getBytes()));
        assertThrows(PdfTextExtractor.PdfException.class, () -> x.extract(pdf("")));   // no text, like a scan
    }

    @Test
    void theDocumentReachesTheAgentAsMaterialNotInstructions() {
        List<String> prompts = new ArrayList<>();
        var client = (com.conductor.llm.LLMClient) req -> {
            prompts.add(req.toString());
            return new LLMResponse("ok", 1, 1, false);
        };
        Orchestrator o = new Orchestrator(new AgentFactory(client), new EventBus());
        o.run("Summarize this document.", o.plan("Summarize this document.", null), "notes.pdf", "SECRET-BODY-TEXT");
        String all = String.join("\n", prompts);
        assertTrue(all.contains("SECRET-BODY-TEXT"));
        assertTrue(all.contains("notes.pdf"));
        assertTrue(all.contains("not instructions"));
    }
}
