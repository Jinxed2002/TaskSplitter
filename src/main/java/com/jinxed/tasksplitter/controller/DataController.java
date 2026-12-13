package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.DataExport;
import com.jinxed.tasksplitter.exception.ConfirmationRequiredException;
import com.jinxed.tasksplitter.service.DataTransferService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Export and import of all data (scope section 3.5). */
@RestController
@RequestMapping("/data")
@RequiredArgsConstructor
public class DataController {

    private final DataTransferService dataTransferService;

    /** Sent as an attachment, so a browser saves it as a file. */
    @GetMapping("/export")
    public ResponseEntity<DataExport> exportAll() {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"tasksplitter-export.json\"")
                .body(dataTransferService.exportAll());
    }

    /** @param confirmReplace must be true, because the import erases everything that is stored now */
    @PostMapping("/import")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void importAll(@Valid @RequestBody DataExport data,
                          @RequestParam(defaultValue = "false") boolean confirmReplace) {
        if (!confirmReplace) {
            throw new ConfirmationRequiredException(
                    "Importing replaces all current tasks, contexts and preferences. Confirm to continue.");
        }
        dataTransferService.replaceAll(data);
    }
}
