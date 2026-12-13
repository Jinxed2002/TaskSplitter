package com.jinxed.tasksplitter.controller;

import com.jayway.jsonpath.JsonPath;
import com.jinxed.tasksplitter.dto.DataExport;
import com.jinxed.tasksplitter.dto.PreferencesDto;
import com.jinxed.tasksplitter.entity.preferences.UserPreferences;
import com.jinxed.tasksplitter.service.DataTransferService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.closeTo;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Every endpoint over HTTP: routes, JSON and error responses. The rules are covered by the service tests. */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ApiTest {

    @Autowired MockMvc mvc;
    @Autowired DataTransferService data;

    @BeforeEach
    void eraseEverything() {
        data.replaceAll(new DataExport(1, Instant.now(), PreferencesDto.from(UserPreferences.defaults()),
                List.of(), List.of()));
    }

    private ResultActions send(HttpMethod method, String url) throws Exception {
        return mvc.perform(request(method, url));
    }

    private ResultActions send(HttpMethod method, String url, String json) throws Exception {
        return mvc.perform(request(method, url).contentType(MediaType.APPLICATION_JSON).content(json));
    }

    private ResultActions get(String url) throws Exception {
        return send(HttpMethod.GET, url);
    }

    private ResultActions post(String url, String json) throws Exception {
        return send(HttpMethod.POST, url, json);
    }

    private ResultActions put(String url, String json) throws Exception {
        return send(HttpMethod.PUT, url, json);
    }

    private static String body(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private static int id(ResultActions result) throws Exception {
        return JsonPath.read(body(result), "$.id");
    }

    private int task(Integer parentId, String title, int minutes) throws Exception {
        return id(post("/tasks", """
                {"parentId": %s, "title": "%s", "timeEstimateMinutes": %d}""".formatted(parentId, title, minutes))
                .andExpect(status().isCreated()));
    }

    private static void expectProblem(ResultActions result, int status, String code) throws Exception {
        result.andExpect(status().is(status))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.status").value(status))
                .andExpect(jsonPath("$.code").value(code))
                .andExpect(jsonPath("$.detail").isNotEmpty());
    }

    // --- tasks

    @Test
    void taskIsCreatedReadUpdatedAndDeleted() throws Exception {
        ResultActions created = post("/tasks", """
                {"title": "Write report", "timeEstimateMinutes": 90, "uncertainty": 2, "effort": 2,
                 "requirements": ["Data", "Template", "Laptop"], "urgency": "HIGH", "dueDate": "2030-01-31"}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.flagState").value("SPLIT_ME"))
                .andExpect(jsonPath("$.complexity.score").value(closeTo(2.35, 1e-9)))
                .andExpect(jsonPath("$.dueDate").value("2030-01-31"));
        int id = id(created);
        created.andExpect(header().string("Location", endsWith("/tasks/" + id)));

        get("/tasks/" + id).andExpect(status().isOk()).andExpect(jsonPath("$.title").value("Write report"));
        int version = JsonPath.read(body(get("/tasks/" + id)), "$.version");
        String edit = """
                {"version": %d, "title": "Write short report", "timeEstimateMinutes": 20}""".formatted(version);
        put("/tasks/" + id, edit).andExpect(status().isOk())
                .andExpect(jsonPath("$.flagState").value("OK"))
                .andExpect(jsonPath("$.urgency").doesNotExist());
        expectProblem(put("/tasks/" + id, edit), 409, "STALE_DATA");

        send(HttpMethod.DELETE, "/tasks/" + id).andExpect(status().isNoContent());
        expectProblem(get("/tasks/" + id), 404, "NOT_FOUND");
    }

    @Test
    void splitMismatchAndFlagActions() throws Exception {
        int parent = task(null, "Big", 90);
        post("/tasks/" + parent + "/dismiss-split-flag", "").andExpect(status().isOk())
                .andExpect(jsonPath("$.flagState").value("OK"));
        post("/tasks/" + parent + "/subtasks", """
                {"lines": [{"title": "a", "timeEstimateMinutes": 40}, {"title": "b", "timeEstimateMinutes": 100}]}""")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.subtasks", hasSize(2)))
                .andExpect(jsonPath("$.remainingMinutes").value(-50))
                .andExpect(jsonPath("$.parent.mismatchFlagged").value(true));
        send(HttpMethod.POST, "/tasks/" + parent + "/dismiss-mismatch-flag").andExpect(status().isOk())
                .andExpect(jsonPath("$.mismatchFlagged").value(false));
        send(HttpMethod.POST, "/tasks/" + parent + "/accept-children-total").andExpect(status().isOk())
                .andExpect(jsonPath("$.timeEstimateMinutes").value(140));
        expectProblem(send(HttpMethod.POST, "/tasks/" + parent + "/dismiss-mismatch-flag"), 422, "BUSINESS_RULE");
    }

    @Test
    void statusMilestoneAndCompletedView() throws Exception {
        int parent = task(null, "Project", 30);
        int child = task(parent, "Only step", 30);
        expectProblem(put("/tasks/" + parent + "/status", "{\"status\": \"DONE\"}"), 422, "BUSINESS_RULE");
        put("/tasks/" + child + "/status", "{\"status\": \"DONE\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.completedAt").isNotEmpty());
        put("/tasks/" + parent + "/milestone-mark", "{\"milestoneMark\": \"MARKED\"}").andExpect(status().isOk());
        get("/views/completed?search=proj").andExpect(status().isOk())
                .andExpect(jsonPath("$.milestones[0].taskId").value(parent))
                .andExpect(jsonPath("$.groups[0].tasks", hasSize(1)));

        expectProblem(send(HttpMethod.DELETE, "/tasks/" + parent), 409, "CONFIRMATION_REQUIRED");
        send(HttpMethod.DELETE, "/tasks/" + parent + "?includeCompleted=true").andExpect(status().isNoContent());
    }

    @Test
    void dependenciesMoveAndMerge() throws Exception {
        int parent = task(null, "Parent", 60);
        int a = task(parent, "a", 10);
        int b = task(parent, "b", 20);
        put("/tasks/" + b + "/dependencies", "{\"dependencyIds\": [%d]}".formatted(a)).andExpect(status().isOk())
                .andExpect(jsonPath("$.blocked").value(true));
        expectProblem(put("/tasks/" + a + "/dependencies", "{\"dependencyIds\": [%d]}".formatted(b)),
                422, "BUSINESS_RULE");

        // Leaving out the confirmation counts as not confirmed, and leaving out the parent promotes.
        expectProblem(post("/tasks/" + b + "/move", "{}"), 409, "CONFIRMATION_REQUIRED");
        post("/tasks/" + b + "/move", "{\"confirmClearDependencies\": true}").andExpect(status().isOk())
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(jsonPath("$.dependencyIds", hasSize(0)));
        post("/tasks/" + b + "/move", "{\"newParentId\": %d, \"position\": 0}".formatted(parent))
                .andExpect(status().isOk()).andExpect(jsonPath("$.position").value(0));

        post("/tasks/" + a + "/merge", "{\"targetId\": %d}".formatted(b)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(b))
                .andExpect(jsonPath("$.timeEstimateMinutes").value(30));
        expectProblem(get("/tasks/" + a), 404, "NOT_FOUND");
    }

    // --- views

    @Test
    void workingViewsAndSuggestionsAcceptFilters() throws Exception {
        int parent = task(null, "Parent", 100);
        int small = task(parent, "small", 10);
        int big = task(parent, "big", 90);
        get("/views/tree").andExpect(status().isOk())
                .andExpect(jsonPath("$[0].task.id").value(parent))
                .andExpect(jsonPath("$[0].children", hasSize(2)));
        get("/views/tree?flag=SPLIT_ME&status=NOT_STARTED").andExpect(jsonPath("$[0].children", hasSize(1)))
                .andExpect(jsonPath("$[0].children[0].task.id").value(big));
        get("/views/graph").andExpect(status().isOk())
                .andExpect(jsonPath("$.nodes", hasSize(3)))
                .andExpect(jsonPath("$.edges[0].type").value("HIERARCHY"));
        get("/views/matrix").andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(2)));
        get("/views/suggested").andExpect(status().isOk()).andExpect(jsonPath("$.availableMinutes").value(30));
        get("/views/suggested?availableMinutes=20&energy=LOW").andExpect(status().isOk())
                .andExpect(jsonPath("$.suggestions[0].task.id").value(small))
                .andExpect(jsonPath("$.suggestions[0].reason").value("Fits 20 min"))
                .andExpect(jsonPath("$.needsSplitting[0].task.id").value(big));
    }

    // --- contexts, preferences, data

    @Test
    void contextsAreManaged() throws Exception {
        int phone = id(post("/contexts", "{\"name\": \"Phone\"}").andExpect(status().isCreated()));
        int home = id(post("/contexts", "{\"name\": \"Home\"}").andExpect(status().isCreated()));
        expectProblem(post("/contexts", "{\"name\": \"phone\"}"), 422, "BUSINESS_RULE");
        put("/contexts/" + home, "{\"name\": \"House\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("House"));
        put("/contexts/order", "{\"contextIds\": [%d, %d]}".formatted(home, phone)).andExpect(status().isOk());
        get("/contexts").andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(home));
        send(HttpMethod.DELETE, "/contexts/" + home).andExpect(status().isNoContent());
        get("/contexts").andExpect(jsonPath("$", hasSize(1)));
    }

    @Test
    void preferencesRoundTripAndReset() throws Exception {
        String stored = body(get("/preferences").andExpect(status().isOk()));
        String changed = stored.replace("\"maxEffectiveMinutes\":45", "\"maxEffectiveMinutes\":25");
        assertThat(changed).isNotEqualTo(stored);
        put("/preferences", changed).andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.maxEffectiveMinutes").value(25));
        expectProblem(put("/preferences", changed), 409, "STALE_DATA");
        send(HttpMethod.POST, "/preferences/reset").andExpect(status().isOk())
                .andExpect(jsonPath("$.limits.maxEffectiveMinutes").value(45));
        expectProblem(put("/preferences", body(get("/preferences")).replace("\"timeBand1Max\":15", "\"timeBand1Max\":99")),
                400, "VALIDATION_FAILED");
    }

    @Test
    void exportCanBeImportedAgainOnceConfirmed() throws Exception {
        int parent = task(null, "Parent", 60);
        task(parent, "Child", 60);
        String export = body(get("/data/export").andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("attachment"))));
        task(null, "Added later", 5);

        expectProblem(post("/data/import", export), 409, "CONFIRMATION_REQUIRED");
        get("/views/tree").andExpect(jsonPath("$", hasSize(2)));
        post("/data/import?confirmReplace=true", export).andExpect(status().isNoContent());
        get("/views/tree").andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].children[0].task.title").value("Child"));
    }

    // --- errors

    @Test
    void invalidFieldsAreListed() throws Exception {
        ResultActions result = post("/tasks", "{\"title\": \" \", \"timeEstimateMinutes\": 0}");
        expectProblem(result, 400, "VALIDATION_FAILED");
        result.andExpect(jsonPath("$.errors", hasSize(2)))
                .andExpect(jsonPath("$.errors[0].field").value("timeEstimateMinutes"))
                .andExpect(jsonPath("$.errors[1].field").value("title"));

        ResultActions nested = post("/tasks/1/subtasks", "{\"lines\": [{\"title\": \"a\"}]}");
        expectProblem(nested, 400, "VALIDATION_FAILED");
        nested.andExpect(jsonPath("$.errors[0].field").value("lines[0].timeEstimateMinutes"));

        expectProblem(get("/views/suggested?availableMinutes=0"), 400, "VALIDATION_FAILED");
        ResultActions filter = get("/views/tree?flag=WRONG");
        expectProblem(filter, 400, "VALIDATION_FAILED");
        filter.andExpect(jsonPath("$.errors[0].message").value("has an invalid value \"WRONG\""));
    }

    @Test
    void unreadableRequestsAreExplained() throws Exception {
        expectProblem(post("/tasks", "{broken"), 400, "BAD_REQUEST");
        expectProblem(post("/tasks", ""), 400, "BAD_REQUEST");
        ResultActions badEnum = post("/tasks", """
                {"title": "a", "timeEstimateMinutes": 5, "urgency": "SOON"}""");
        expectProblem(badEnum, 400, "BAD_REQUEST");
        badEnum.andExpect(jsonPath("$.detail").value(containsString("urgency")))
                .andExpect(jsonPath("$.detail").value(containsString("LOW, MEDIUM, HIGH")))
                .andExpect(jsonPath("$.detail", not(containsString("com.jinxed"))));
        expectProblem(get("/tasks/abc"), 400, "BAD_REQUEST");
    }

    @Test
    void unknownRoutesAndMethodsUseTheSameFormat() throws Exception {
        expectProblem(get("/nothing-here"), 404, "NOT_FOUND");
        expectProblem(send(HttpMethod.DELETE, "/preferences"), 405, "REQUEST_NOT_SUPPORTED");
    }
}
