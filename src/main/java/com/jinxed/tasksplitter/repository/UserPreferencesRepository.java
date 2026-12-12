package com.jinxed.tasksplitter.repository;

import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserPreferencesRepository extends JpaRepository<UserPreferences, Long> {
}
