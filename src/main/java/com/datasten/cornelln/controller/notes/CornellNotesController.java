package com.datasten.cornelln.controller.notes;

import com.datasten.cornelln.dto.AIAnalysisResult;
import com.datasten.cornelln.dto.CornellNoteRequestDto;
import com.datasten.cornelln.service.AIService;
import com.datasten.cornelln.service.CornellNotesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/notes")
@RequiredArgsConstructor
public class CornellNotesController {

    private final CornellNotesService cornellNotesService;
    private final AIService aiService;

    /**
     * POST /api/notes/generate
     *
     * <p>Body (JSON):
     * <pre>
     * {
     *   "data": ["title", "notes", "keywords", "summary"]
     * }
     * </pre>
     *
     * @return PDF file as application/pdf
     */
    @PostMapping("/generate")
    public ResponseEntity<byte[]> generate(@Valid @RequestBody CornellNoteRequestDto request) throws IOException {

            byte[] pdf = cornellNotesService.generate(request);

            String filename = sanitizeFilename(request.title()) + ".pdf";

            return ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_PDF)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                    .body(pdf);
    }

    /**
     * POST /api/notes/ai-generate
     *
     * <p>Accepts a multipart PDF or image file, sends it to the Claude AI API
     * for summarisation, keyword extraction and compendium generation, then
     * produces a Cornell Notes PDF from the AI response.
     *
     * @param file PDF or image (jpg, png, gif, webp)
     * @return Cornell Notes PDF as application/pdf
     */
    @PostMapping(value = "/ai-generate", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<?> aiGenerate(@RequestParam("file") MultipartFile file) {
        if (file.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("error", "No file provided."));
        }

        String contentType = file.getContentType();
        if (!"application/pdf".equals(contentType)
                && (contentType == null || !contentType.startsWith("image/"))) {
            return ResponseEntity.badRequest().body(Map.of("error", "File must be a PDF or image."));
        }

        AIAnalysisResult analysis;
        try {
            analysis = aiService.analyze(file);
        } catch (IOException e) {
            String message = extractApiMessage(e.getMessage());
            return ResponseEntity.status(502).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("error", message));
        }

        byte[] pdf;
        try {
            pdf = cornellNotesService.generate(
                    analysis.title(),
                    analysis.notes(),
                    analysis.keywords(),
                    analysis.summary()
            );
        } catch (IOException e) {
            return ResponseEntity.internalServerError()
                    .body(Map.of("error", "Failed to generate PDF: " + e.getMessage()));
        }

        String filename = sanitizeFilename(analysis.title()) + ".pdf";

        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .body(pdf);
    }

    /** Extract the human-readable message from a Claude API error string, or return it as-is. */
    private String extractApiMessage(String raw) {
        if (raw == null) return "Unknown error.";
        // raw looks like: "Claude API error 400: {"type":"error","error":{"message":"..."}}"
        int idx = raw.indexOf("\"message\":\"");
        if (idx >= 0) {
            int start = idx + 11;
            int end = raw.indexOf('"', start);
            if (end > start) return raw.substring(start, end);
        }
        return raw;
    }

    private String sanitizeFilename(String title) {
        if (title == null || title.isBlank()) return "cornell_notes";
        return title.replaceAll("[^a-zA-Z0-9_\\-]", "_").toLowerCase();
    }
}
