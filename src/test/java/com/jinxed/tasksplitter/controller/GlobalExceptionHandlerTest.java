package com.jinxed.tasksplitter.controller;

import com.jinxed.tasksplitter.dto.CreateTaskRequest;
import com.jinxed.tasksplitter.exception.GlobalExceptionHandler;
import jakarta.validation.ConstraintViolationException;
import jakarta.validation.Valid;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** The errors that a normal request cannot easily provoke. */
class GlobalExceptionHandlerTest {

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new FailingController())
            .setControllerAdvice(new GlobalExceptionHandler())
            .build();

    @Test
    void concurrentChangesAreConflicts() throws Exception {
        mvc.perform(get("/fail/locking")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("STALE_DATA"));
        mvc.perform(get("/fail/constraint")).andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CONFLICT"))
                .andExpect(jsonPath("$.detail", not(containsString("secret"))));
    }

    @Test
    void unexpectedErrorsRevealNothing() throws Exception {
        mvc.perform(get("/fail/unexpected")).andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
                .andExpect(jsonPath("$.detail", not(containsString("secret"))));
    }

    @Test
    void serviceValidationNamesTheFieldOnly() throws Exception {
        mvc.perform(get("/fail/validation")).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_FAILED"))
                .andExpect(jsonPath("$.errors[0].field").value("title"));
    }

    @RestController
    static class FailingController {

        @GetMapping("/fail/{kind}")
        void fail(@PathVariable String kind) throws Exception {
            switch (kind) {
                case "locking" -> throw new ObjectOptimisticLockingFailureException("Task", 1L);
                case "constraint" -> throw new DataIntegrityViolationException("secret table name");
                case "validation" -> throw serviceViolation();
                default -> throw new IllegalStateException("secret");
            }
        }

        public void create(@Valid CreateTaskRequest request) {
        }

        private ConstraintViolationException serviceViolation() throws Exception {
            try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
                return new ConstraintViolationException(factory.getValidator().forExecutables().validateParameters(
                        this, getClass().getMethod("create", CreateTaskRequest.class),
                        new Object[]{CreateTaskRequest.of(null, " ", 5)}));
            }
        }
    }
}
