package edu.kuet.classsync.form.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import edu.kuet.classsync.form.repository.ClassFormRepository;
import edu.kuet.classsync.form.repository.FormResponseRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class FormControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired ClassFormRepository formRepository;
    @Autowired FormResponseRepository responseRepository;

    @BeforeEach
    void cleanup() {
        responseRepository.deleteAll();
        formRepository.deleteAll();
    }

    @Test
    void createSubmitFilterAndUnsubmit_flow() throws Exception {
        String crBearer = auth.bearer(RoleName.CR);
        User student = auth.createUser(RoleName.STUDENT);
        String studentBearer = auth.bearer(student);
        Instant futureDeadline = Instant.now().plus(3, ChronoUnit.DAYS);

        String body = mvc.perform(post("/api/v1/forms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Tour Registration","description":"Annual tour","url":"https://forms.example/tour","deadline":"%s"}"""
                                .formatted(futureDeadline)))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.title").value("Tour Registration"))
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mvc.perform(get("/api/v1/forms?status=pending").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].submittedByMe").value(false));

        mvc.perform(post("/api/v1/forms/" + id + "/submit").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.student.id").value(student.getId()));

        mvc.perform(get("/api/v1/forms?status=completed").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].submittedByMe").value(true))
                .andExpect(jsonPath("$.content[0].submittedCount").value(1));

        mvc.perform(delete("/api/v1/forms/" + id + "/submit").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/forms?status=pending").header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1));
    }

    @Test
    void create_asStudent_returns403_andSubmitAfterDeadlineReturns400() throws Exception {
        mvc.perform(post("/api/v1/forms")
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.STUDENT))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Hack","url":"https://forms.example/hack"}"""))
                .andExpect(status().isForbidden());

        String crBearer = auth.bearer(RoleName.CR);
        Instant pastDeadline = Instant.now().minus(1, ChronoUnit.DAYS);
        String body = mvc.perform(post("/api/v1/forms")
                        .header(HttpHeaders.AUTHORIZATION, crBearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Closed Form","url":"https://forms.example/closed","deadline":"%s"}"""
                                .formatted(pastDeadline)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Integer id = JsonPath.read(body, "$.id");

        mvc.perform(post("/api/v1/forms/" + id + "/submit")
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.STUDENT)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Form deadline has passed"));
    }
}
