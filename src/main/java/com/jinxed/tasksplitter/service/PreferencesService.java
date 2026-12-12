package com.jinxed.tasksplitter.service;

import com.jinxed.tasksplitter.dto.PreferencesDto;
import com.jinxed.tasksplitter.entity.TaskContext;
import com.jinxed.tasksplitter.entity.preferences.EntryDefaults;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import com.jinxed.tasksplitter.exception.ResourceNotFoundException;
import com.jinxed.tasksplitter.exception.StaleDataException;
import com.jinxed.tasksplitter.repository.TaskContextRepository;
import com.jinxed.tasksplitter.repository.UserPreferencesRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import java.util.Objects;

/** User settings (scope section 3.5). */
@Service
@Validated
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PreferencesService {

    private final UserPreferencesRepository preferencesRepository;
    private final TaskContextRepository contextRepository;

    public PreferencesDto get() {
        return PreferencesDto.from(current());
    }

    @Transactional
    public PreferencesDto update(@Valid PreferencesDto request) {
        UserPreferences preferences = current();
        if (request.version() != null && !Objects.equals(request.version(), preferences.getVersion())) {
            throw new StaleDataException("The preferences changed since they were loaded. Reload and try again.");
        }
        TaskContext defaultContext = null;
        Long contextId = request.entry().defaultContextId();
        if (contextId != null) {
            defaultContext = contextRepository.findById(contextId)
                    .orElseThrow(() -> new ResourceNotFoundException("Context " + contextId + " does not exist"));
        }
        preferences.setLimits(request.limits());
        preferences.setScoring(request.scoring());
        preferences.setMismatch(request.mismatch());
        preferences.setEntry(EntryDefaults.builder()
                .defaultUrgency(request.entry().defaultUrgency())
                .defaultImportance(request.entry().defaultImportance())
                .defaultContext(defaultContext)
                .subtasksInheritAttributes(request.entry().subtasksInheritAttributes())
                .build());
        preferences.setSuggestions(request.suggestions());
        preferences.setDisplay(request.display());
        preferences.getQuickPickMinutes().clear();
        preferences.getQuickPickMinutes().addAll(request.quickPickMinutes());
        return PreferencesDto.from(preferencesRepository.saveAndFlush(preferences));
    }

    //TODO: clarify the need of return value here
    @Transactional
    public PreferencesDto reset() {
        UserPreferences preferences = current();
        preferences.resetToDefaults();
        return PreferencesDto.from(preferencesRepository.saveAndFlush(preferences));
    }

    /** The stored settings, or unsaved defaults until the user first changes something. */
    UserPreferences current() {
        return preferencesRepository.findById(UserPreferences.SINGLETON_ID).orElseGet(UserPreferences::defaults);
    }
}
