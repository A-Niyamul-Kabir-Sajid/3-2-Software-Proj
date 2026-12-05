package edu.kuet.classsync.poll;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ClassroomPollControllerIT {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;
    @Autowired PollBallotRepository ballotRepository;
    @Autowired PollVoterRecordRepository voterRecordRepository;
    @Autowired PollRepository pollRepository;

    @AfterEach
    void cleanup() {
        ballotRepository.deleteAll();
        voterRecordRepository.deleteAll();
        pollRepository.deleteAll();
    }

    @Test
    void poll_allFourSettingCombinations_enforceAnonymityResultTimingDuplicatesCloseAndAbstainers() throws Exception {
        String crBearer = auth.bearer(RoleName.STUDENT);
        User teacher = auth.createUser(RoleName.STUDENT);
        String teacherBearer = "Bearer " + auth.tokenFor(teacher);
        User voter = auth.createUser(RoleName.STUDENT);
        String voterBearer = "Bearer " + auth.tokenFor(voter);
        User abstainer = auth.createUser(RoleName.STUDENT);
        String abstainerBearer = "Bearer " + auth.tokenFor(abstainer);

        JsonNode room = createClassroom(crBearer, "PollRoom-" + UUID.randomUUID().toString().substring(0, 6));
        String base = "/api/v1/classrooms/" + room.get("id").asLong();

        String invite = json.readTree(mvc.perform(post(base + "/teacher-invite").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
        mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem").header(HttpHeaders.AUTHORIZATION, teacherBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"" + invite + "\"}"))
                .andExpect(status().isOk());

        for (Object[] st : new Object[][]{{voter, voterBearer}, {abstainer, abstainerBearer}}) {
            User u = (User) st[0];
            String b = (String) st[1];
            mvc.perform(post("/api/v1/classrooms/join").header(HttpHeaders.AUTHORIZATION, b)
                    .contentType(MediaType.APPLICATION_JSON).content("{\"key\":" + room.get("studentKey") + "}"))
                    .andExpect(status().isOk());
            mvc.perform(post(base + "/requests/" + u.getId() + "/approve").header(HttpHeaders.AUTHORIZATION, crBearer))
                    .andExpect(status().isNoContent());
        }

        // 1) ANONYMOUS + AFTER_VOTE
        JsonNode anonAfterVote = createPoll(teacherBearer, base, "Q1: Anon After Vote", "ANONYMOUS", "AFTER_VOTE");
        long q1Id = anonAfterVote.get("id").asLong();
        long q1Opt0 = anonAfterVote.get("options").get(0).get("id").asLong();

        // Before voting, voter & abstainer see no totals
        mvc.perform(get(base + "/polls/" + q1Id).header(HttpHeaders.AUTHORIZATION, voterBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(false))
                .andExpect(jsonPath("$.totalVotes").doesNotExist());

        // Voter votes -> sees aggregate totals immediately, no voter names; duplicate vote returns 409
        mvc.perform(post(base + "/polls/" + q1Id + "/vote").header(HttpHeaders.AUTHORIZATION, voterBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q1Opt0 + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());
        mvc.perform(post(base + "/polls/" + q1Id + "/vote").header(HttpHeaders.AUTHORIZATION, voterBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q1Opt0 + "}"))
                .andExpect(status().isConflict());

        // Abstainer still sees no totals while poll is open; creator sees aggregate only (no voters!)
        mvc.perform(get(base + "/polls/" + q1Id).header(HttpHeaders.AUTHORIZATION, abstainerBearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultsVisible").value(false));
        mvc.perform(get(base + "/polls/" + q1Id).header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());

        // CR cannot close teacher's poll
        mvc.perform(post(base + "/polls/" + q1Id + "/close").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isForbidden());

        // Teacher closes poll -> abstainer now sees final totals; vote after close rejected (400)
        mvc.perform(post(base + "/polls/" + q1Id + "/close").header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isOk());
        mvc.perform(get(base + "/polls/" + q1Id).header(HttpHeaders.AUTHORIZATION, abstainerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(1));
        mvc.perform(post(base + "/polls/" + q1Id + "/vote").header(HttpHeaders.AUTHORIZATION, abstainerBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q1Opt0 + "}"))
                .andExpect(status().isBadRequest());

        // 2) ANONYMOUS + AFTER_CLOSE
        JsonNode anonAfterClose = createPoll(crBearer, base, "Q2: Anon After Close", "ANONYMOUS", "AFTER_CLOSE");
        long q2Id = anonAfterClose.get("id").asLong();
        long q2Opt0 = anonAfterClose.get("options").get(0).get("id").asLong();
        mvc.perform(post(base + "/polls/" + q2Id + "/vote").header(HttpHeaders.AUTHORIZATION, voterBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q2Opt0 + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.hasVoted").value(true))
                .andExpect(jsonPath("$.resultsVisible").value(false))
                .andExpect(jsonPath("$.totalVotes").doesNotExist())
                .andExpect(jsonPath("$.options[0].voteCount").doesNotExist());

        mvc.perform(post(base + "/polls/" + q2Id + "/close").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());

        // 3) NAMED + AFTER_VOTE
        JsonNode namedAfterVote = createPoll(crBearer, base, "Q3: Named After Vote", "NAMED", "AFTER_VOTE");
        long q3Id = namedAfterVote.get("id").asLong();
        long q3Opt0 = namedAfterVote.get("options").get(0).get("id").asLong();
        mvc.perform(post(base + "/polls/" + q3Id + "/vote").header(HttpHeaders.AUTHORIZATION, voterBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q3Opt0 + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.options[0].voteCount").value(1))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());
        // Creator sees voter name!
        mvc.perform(get(base + "/polls/" + q3Id).header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.options[0].voters.length()").value(1))
                .andExpect(jsonPath("$.options[0].voters[0].id").value(voter.getId()));

        // 4) NAMED + AFTER_CLOSE
        JsonNode namedAfterClose = createPoll(crBearer, base, "Q4: Named After Close", "NAMED", "AFTER_CLOSE");
        long q4Id = namedAfterClose.get("id").asLong();
        long q4Opt0 = namedAfterClose.get("options").get(0).get("id").asLong();
        mvc.perform(post(base + "/polls/" + q4Id + "/vote").header(HttpHeaders.AUTHORIZATION, voterBearer)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"optionId\":" + q4Opt0 + "}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(false))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());

        mvc.perform(post(base + "/polls/" + q4Id + "/close").header(HttpHeaders.AUTHORIZATION, crBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.options[0].voters[0].id").value(voter.getId()));
        mvc.perform(get(base + "/polls/" + q4Id).header(HttpHeaders.AUTHORIZATION, abstainerBearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultsVisible").value(true))
                .andExpect(jsonPath("$.totalVotes").value(1))
                .andExpect(jsonPath("$.options[0].voters").doesNotExist());
    }

    @Test
    void poll_crossRoomAccessDenied_returns403() throws Exception {
        String cr1 = auth.bearer(RoleName.STUDENT);
        String outsider = auth.bearer(RoleName.STUDENT);
        JsonNode room1 = createClassroom(cr1, "Room1Poll-" + UUID.randomUUID().toString().substring(0, 6));
        String base1 = "/api/v1/classrooms/" + room1.get("id").asLong();
        JsonNode created = createPoll(cr1, base1, "Room1 only?", "ANONYMOUS", "AFTER_VOTE");

        mvc.perform(get(base1 + "/polls/" + created.get("id").asLong()).header(HttpHeaders.AUTHORIZATION, outsider))
                .andExpect(status().isForbidden());
        mvc.perform(post(base1 + "/polls/" + created.get("id").asLong() + "/vote")
                        .header(HttpHeaders.AUTHORIZATION, outsider)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"optionId\":" + created.get("options").get(0).get("id").asLong() + "}"))
                .andExpect(status().isForbidden());
    }

    private JsonNode createClassroom(String bearer, String name) throws Exception {
        String body = mvc.perform(post("/api/v1/classrooms")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"" + name + "\",\"role\":\"CR\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private JsonNode createPoll(String bearer, String base, String q, String idMode, String resVis) throws Exception {
        String body = mvc.perform(post(base + "/polls")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"question":"%s","options":["Yes","No"],"identityMode":"%s","resultVisibility":"%s"}
                                """.formatted(q, idMode, resVis)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }
}
