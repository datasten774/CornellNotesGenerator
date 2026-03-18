package com.datasten.cornelln.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;

import java.util.List;

/**
 * Input DTO for Cornell Notes PDF generation.
 *
 * <p>The {@code data} list must contain exactly 4 elements in this order:
 * <ol>
 *   <li>index 0 – title</li>
 *   <li>index 1 – notes</li>
 *   <li>index 2 – keywords</li>
 *   <li>index 3 – summary</li>
 * </ol>
 */
@Getter
public class CornellNoteRequestDto {

    @NotNull
    @Size(min = 4, max = 4, message = "data must contain exactly 4 elements: [title, notes, keywords, summary]")
    private List<String> data;

    public String title()    { return data.get(0); }
    public String notes()    { return data.get(1); }
    public String keywords() { return data.get(2); }
    public String summary()  { return data.get(3); }
}
