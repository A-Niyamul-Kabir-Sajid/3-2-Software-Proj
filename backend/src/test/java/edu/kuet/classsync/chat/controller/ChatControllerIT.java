package edu.kuet.classsync.chat.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import edu.kuet.classsync.chat.entity.ChatMessage;
import edu.kuet.classsync.chat.repository.ChatMessageRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class ChatControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired ChatMessageRepository repository;

    @BeforeEach
    void cleanMessages() {
        repository.deleteAll();
    }

    @Test
    void history_withoutToken_returns401() throws Exception {
        mvc.perform(get("/api/v1/chat/messages"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void history_returnsNewestFirstAndExcludesDeleted() throws Exception {
        User sender = auth.createUser(RoleName.STUDENT);
        String bearer = auth.bearer(sender);

        ChatMessage older = repository.save(new ChatMessage(sender, "Older"));
        ChatMessage newer = repository.save(new ChatMessage(sender, "Newer"));
        ChatMessage deleted = repository.save(new ChatMessage(sender, "Hidden"));
        deleted.setDeleted(true);
        repository.save(deleted);

        mvc.perform(get("/api/v1/chat/messages?size=30")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].content").value("Newer"))
                .andExpect(jsonPath("$[1].content").value("Older"));

        mvc.perform(delete("/api/v1/chat/messages/" + older.getId())
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/chat/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].content").value("Newer"));
    }

    @Test
    void delete_asOtherStudent_returns403() throws Exception {
        User sender = auth.createUser(RoleName.STUDENT);
        User other = auth.createUser(RoleName.STUDENT);
        ChatMessage message = repository.save(new ChatMessage(sender, "Private"));

        mvc.perform(delete("/api/v1/chat/messages/" + message.getId())
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(other)))
                .andExpect(status().isForbidden());
    }
}
