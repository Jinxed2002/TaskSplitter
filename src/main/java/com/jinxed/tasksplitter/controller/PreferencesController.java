package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.PreferencesDto;
import com.jinxed.tasksplitter.service.PreferencesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** User settings (scope section 3.5). */
@RestController
@RequestMapping("/preferences")
@RequiredArgsConstructor
public class PreferencesController {

    private final PreferencesService preferencesService;

    @GetMapping
    public PreferencesDto get() {
        return preferencesService.get();
    }

    @PutMapping
    public PreferencesDto update(@Valid @RequestBody PreferencesDto request) {
        return preferencesService.update(request);
    }

    @PostMapping("/reset")
    public PreferencesDto reset() {
        return preferencesService.reset();
    }
}
