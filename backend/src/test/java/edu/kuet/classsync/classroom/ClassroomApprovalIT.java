package edu.kuet.classsync.classroom;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@IntegrationTest
class ClassroomApprovalIT {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired TestAuthHelper auth;

    @Test
    void onlyRoomCrCanAcceptStudentRequest() throws Exception {
        String cr = auth.bearer(RoleName.STUDENT);
        var student = auth.createUser(RoleName.STUDENT);
        String applicant = "Bearer " + auth.tokenFor(student);
        JsonNode room = json.readTree(mvc.perform(post("/api/v1/classrooms").header("Authorization", cr)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"name\":\"Physics\",\"role\":\"CR\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String requests = "/api/v1/classrooms/" + room.get("id") + "/requests";
        String approve = requests + "/" + student.getId() + "/approve";
        for (int attempt = 0; attempt < 2; attempt++) {
            mvc.perform(post("/api/v1/classrooms/join").header("Authorization", applicant)
                            .contentType(MediaType.APPLICATION_JSON).content("{\"key\":" + room.get("studentKey") + "}"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.approved").value(false))
                    .andExpect(jsonPath("$.studentKey").doesNotExist());
        }
        mvc.perform(get(requests).header("Authorization", cr)).andExpect(jsonPath("$.length()").value(1));
        mvc.perform(post(approve).header("Authorization", applicant)).andExpect(status().isForbidden());
        String path = "/api/v1/classrooms/" + room.get("id");
        JsonNode notice = json.readTree(mvc.perform(post(path + "/notices").header("Authorization", cr)
                .contentType(MediaType.APPLICATION_JSON).content("{\"title\":\"room-only-approval-test\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mvc.perform(get(path + "/notices").header("Authorization", applicant)).andExpect(status().isForbidden());
        for (String endpoint : new String[]{"assignments", "files/1", "routine", "forms", "notices?q=test", "subjects", "assignments/1/comments"}) {
            mvc.perform(get("/api/v1/" + endpoint).header("Authorization", applicant)).andExpect(status().isForbidden());
        }
        mvc.perform(get("/api/v1/notices/" + notice.get("id")).header("Authorization", cr))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/notices?q=room-only-approval-test").header("Authorization", cr))
                .andExpect(jsonPath("$.content.length()").value(0));
        mvc.perform(get(path).header("Authorization", applicant)).andExpect(status().isForbidden());
        mvc.perform(post(approve).header("Authorization", auth.bearer(RoleName.CR))).andExpect(status().isForbidden());
        mvc.perform(post(approve).header("Authorization", cr)).andExpect(status().isNoContent());
        mvc.perform(get("/api/v1/assignments").header("Authorization", applicant)).andExpect(status().isForbidden());
        mvc.perform(post("/api/v1/assistant/ask").header("Authorization", applicant)).andExpect(status().isForbidden());
        mvc.perform(get(path).header("Authorization", applicant)).andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].name").value("General"));
        mvc.perform(get(path + "/notices?q=room-only-approval-test").header("Authorization", applicant))
                .andExpect(jsonPath("$.content[0].title").value("room-only-approval-test"));
        mvc.perform(get("/api/v1/classrooms").header("Authorization", applicant))
                .andExpect(jsonPath("$[0].approved").value(true)).andExpect(jsonPath("$[0].role").value("STUDENT"));
    }

    @Test
    void sectionsAndInvitationsStayInTheirClassroom() throws Exception {
        String cr = auth.bearer(RoleName.STUDENT);
        JsonNode first = create(cr, "Physics");
        JsonNode second = create(cr, "Math");
        String path = "/api/v1/classrooms/" + first.get("id");
        String other = "/api/v1/classrooms/" + second.get("id");
        mvc.perform(post(path + "/sections").header("Authorization", cr).contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"B\"}")).andExpect(status().isCreated());
        JsonNode section = json.readTree(mvc.perform(get(path).header("Authorization", cr)).andReturn()
                .getResponse().getContentAsString()).path("sections").get(1).get("id");
        mvc.perform(post(other + "/sections/" + section + "/select").header("Authorization", cr)).andExpect(status().isNotFound());
        mvc.perform(post(path + "/sections/" + section + "/select").header("Authorization", cr)).andExpect(status().isOk());
        String invite = invite(cr, path);
        mvc.perform(post(path + "/teacher-invite/revoke").header("Authorization", cr)).andExpect(status().isOk());
        String teacher = auth.bearer(RoleName.STUDENT);
        redeem(teacher, invite).andExpect(status().isBadRequest());
        String newInvite = invite(cr, path);
        redeem(teacher, newInvite).andExpect(status().isOk()).andExpect(jsonPath("$.role").value("TEACHER"));
        redeem(teacher, newInvite).andExpect(status().isBadRequest());
        mvc.perform(get(other).header("Authorization", teacher)).andExpect(status().isForbidden());
        mvc.perform(post(path + "/student-key/rotate").header("Authorization", cr)).andExpect(status().isOk());
        mvc.perform(post("/api/v1/classrooms/join").header("Authorization", teacher).contentType(MediaType.APPLICATION_JSON)
                .content("{\"key\":" + first.get("studentKey") + "}")).andExpect(status().isBadRequest());
    }

    private JsonNode create(String cr, String name) throws Exception {
        return json.readTree(mvc.perform(post("/api/v1/classrooms").header("Authorization", cr)
                .contentType(MediaType.APPLICATION_JSON).content("{\"role\":\"CR\",\"name\":\"" + name + "\"}"))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
    }

    private String invite(String cr, String path) throws Exception {
        return json.readTree(mvc.perform(post(path + "/teacher-invite").header("Authorization", cr))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).get("token").asText();
    }

    private org.springframework.test.web.servlet.ResultActions redeem(String user, String token) throws Exception {
        return mvc.perform(post("/api/v1/classrooms/teacher-invite/redeem").header("Authorization", user)
                .contentType(MediaType.APPLICATION_JSON).content("{\"key\":\"" + token + "\"}"));
    }
}
