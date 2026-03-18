package com.datasten.cornelln.service;

import com.datasten.cornelln.dto.CornellNoteRequestDto;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

@Service
public class CornellNotesService {

    // ── Page geometry (A4 in points: 1 pt = 1/72 inch) ──────────────────────
    private static final float PAGE_W      = PDRectangle.A4.getWidth();   // 595.28
    private static final float PAGE_H      = PDRectangle.A4.getHeight();  // 841.89
    private static final float MARGIN      = 40f;

    // Row heights
    private static final float HEADER_H    = 50f;
    private static final float SUMMARY_H   = 160f;

    // Vertical divider: keywords column = 30 % of body width
    private static final float DIV_X_RATIO = 0.30f;

    // ── Colours (RGB 0–1) ────────────────────────────────────────────────────
    private static final float[] DARK  = {0.17f, 0.24f, 0.31f};  // #2C3E50
    private static final float[] WHITE = {1f,    1f,    1f   };
    private static final float[] LIGHT = {0.95f, 0.96f, 0.97f};  // subtle bg

    // ── Fonts ────────────────────────────────────────────────────────────────
    private static final float TITLE_SIZE   = 16f;
    private static final float LABEL_SIZE   = 7f;
    private static final float BODY_SIZE    = 9f;
    private static final float BODY_LEADING = BODY_SIZE * 1.45f;

    public byte[] generate(CornellNoteRequestDto request) throws IOException {
        return generate(request.title(), request.notes(), request.keywords(), request.summary());
    }

    public byte[] generate(String title, String notes, String keywords, String summary) throws IOException {
        try (PDDocument doc = new PDDocument();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            PDType1Font fontRegular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
            PDType1Font fontBold    = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
            PDType1Font fontItalic  = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float bodyX  = MARGIN;
                float bodyW  = PAGE_W - 2 * MARGIN;
                float divX   = bodyX + bodyW * DIV_X_RATIO;

                // Y positions (PDFBox origin = bottom-left)
                float outerTop    = PAGE_H - MARGIN;
                float headerTop   = outerTop;
                float headerBot   = headerTop - HEADER_H;
                float summaryTop  = MARGIN + SUMMARY_H;
                float summaryBot  = MARGIN;
                float bodyTop     = headerBot;
                float bodyBot     = summaryTop;

                // ── Outer border ────────────────────────────────────────────
                setStroke(cs, DARK, 1.5f);
                cs.addRect(bodyX, summaryBot, bodyW, PAGE_H - 2 * MARGIN);
                cs.stroke();

                // ── Header background ────────────────────────────────────────
                setFill(cs, DARK);
                cs.addRect(bodyX, headerBot, bodyW, HEADER_H);
                cs.fill();

                // ── Header title text ────────────────────────────────────────
                setFill(cs, WHITE);
                float titleY = headerBot + (HEADER_H - TITLE_SIZE) / 2f + 2f;
                drawCentredString(cs, fontBold, TITLE_SIZE, title, PAGE_W / 2f, titleY);

                // ── Horizontal divider (above summary) ───────────────────────
                setStroke(cs, DARK, 1f);
                cs.moveTo(bodyX, summaryTop);
                cs.lineTo(bodyX + bodyW, summaryTop);
                cs.stroke();

                // ── Vertical divider (keywords | notes) ─────────────────────
                cs.moveTo(divX, bodyBot);
                cs.lineTo(divX, bodyTop);
                cs.stroke();

                // ── Section labels ───────────────────────────────────────────
                float labelGray[] = {0.50f, 0.51f, 0.52f};
                setFill(cs, labelGray);
                drawString(cs, fontItalic, LABEL_SIZE, "KEYWORDS / CUES",
                        bodyX + 4, bodyTop - LABEL_SIZE - 2);
                drawString(cs, fontItalic, LABEL_SIZE, "NOTES",
                        divX  + 4, bodyTop - LABEL_SIZE - 2);
                drawString(cs, fontItalic, LABEL_SIZE, "SUMMARY",
                        bodyX + 4, summaryTop - LABEL_SIZE - 2);

                // ── Body text ────────────────────────────────────────────────
                setFill(cs, DARK);

                float bodyTextTop = bodyTop - LABEL_SIZE - 8;
                float bodyTextH   = bodyTextTop - bodyBot - 4;

                // Keywords column
                drawWrappedText(cs, fontRegular, BODY_SIZE, keywords,
                        bodyX + 5,
                        bodyTextTop,
                        divX - bodyX - 10,
                        bodyTextH);

                // Notes column
                drawWrappedText(cs, fontRegular, BODY_SIZE, notes,
                        divX + 5,
                        bodyTextTop,
                        bodyX + bodyW - divX - 10,
                        bodyTextH);

                // Summary
                float summaryTextTop = summaryTop - LABEL_SIZE - 8;
                drawWrappedText(cs, fontRegular, BODY_SIZE, summary,
                        bodyX + 5,
                        summaryTextTop,
                        bodyW - 10,
                        summaryTextTop - summaryBot - 4);
            }

            doc.save(out);
            return out.toByteArray();
        }
    }

    // ── Helpers ──────────────────────────────────────────────────────────────

    private void drawCentredString(PDPageContentStream cs, PDType1Font font, float size,
                                   String text, float cx, float y) throws IOException {
        String safe = sanitize(text);
        float tw = font.getStringWidth(safe) / 1000f * size;
        drawString(cs, font, size, safe, cx - tw / 2f, y);
    }

    private void drawString(PDPageContentStream cs, PDType1Font font, float size,
                            String text, float x, float y) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(sanitize(text));
        cs.endText();
    }

    /**
     * Draws word-wrapped text inside a bounding box.
     *
     * @param x      left edge
     * @param topY   top edge (text starts just below this)
     * @param maxW   maximum width
     * @param maxH   maximum height (clipped)
     */
    private void drawWrappedText(PDPageContentStream cs, PDType1Font font, float size,
                                 String text, float x, float topY,
                                 float maxW, float maxH) throws IOException {
        if (text == null || text.isBlank()) return;

        List<String> lines = wrapText(font, size, text, maxW);
        float curY = topY - size;
        float minY = topY - maxH;

        cs.setFont(font, size);
        for (String line : lines) {
            if (curY < minY) break;
            cs.beginText();
            cs.newLineAtOffset(x, curY);
            cs.showText(line);
            cs.endText();
            curY -= BODY_LEADING;
        }
    }

    private List<String> wrapText(PDType1Font font, float size,
                                  String text, float maxW) throws IOException {
        List<String> result = new ArrayList<>();
        for (String paragraph : text.split("\n", -1)) {
            if (paragraph.isBlank()) {
                result.add("");
                continue;
            }
            String[] words = paragraph.split(" ");
            StringBuilder line = new StringBuilder();
            for (String word : words) {
                String candidate = line.isEmpty() ? word : line + " " + word;
                float w = font.getStringWidth(sanitize(candidate)) / 1000f * size;
                if (w > maxW && !line.isEmpty()) {
                    result.add(line.toString());
                    line = new StringBuilder(word);
                } else {
                    line = new StringBuilder(candidate);
                }
            }
            if (!line.isEmpty()) result.add(line.toString());
        }
        return result;
    }

    /** Strips characters outside the WinAnsiEncoding range to avoid PDFBox errors. */
    private String sanitize(String text) {
        if (text == null) return "";
        return text.chars()
                .filter(c -> c >= 32 && c <= 255)
                .collect(StringBuilder::new, StringBuilder::appendCodePoint, StringBuilder::append)
                .toString();
    }

    private void setFill(PDPageContentStream cs, float[] rgb) throws IOException {
        cs.setNonStrokingColor(rgb[0], rgb[1], rgb[2]);
    }

    private void setStroke(PDPageContentStream cs, float[] rgb, float width) throws IOException {
        cs.setStrokingColor(rgb[0], rgb[1], rgb[2]);
        cs.setLineWidth(width);
    }
}
