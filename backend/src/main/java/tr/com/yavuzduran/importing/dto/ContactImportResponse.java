package tr.com.yavuzduran.importing.dto;

import java.util.List;

/** @param problems one line per row that could not be imported */
public record ContactImportResponse(int created, int merged, int skipped, List<String> problems) {
}
