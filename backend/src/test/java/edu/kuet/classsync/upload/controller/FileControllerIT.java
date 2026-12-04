package edu.kuet.classsync.upload.controller;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import edu.kuet.classsync.assignment.repository.AssignmentRepository;
import edu.kuet.classsync.assignment.repository.SubmissionRepository;
import edu.kuet.classsync.comment.repository.CommentRepository;
import edu.kuet.classsync.support.IntegrationTest;
import edu.kuet.classsync.support.TestAuthHelper;
import edu.kuet.classsync.upload.repository.AttachmentRepository;
import edu.kuet.classsync.user.entity.RoleName;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@IntegrationTest
class FileControllerIT {

    @Autowired MockMvc mvc;
    @Autowired TestAuthHelper auth;
    @Autowired AttachmentRepository attachmentRepository;
    @Autowired AssignmentRepository assignmentRepository;
    @Autowired SubmissionRepository submissionRepository;
    @Autowired CommentRepository commentRepository;

    @BeforeEach
    void cleanup() {
        commentRepository.deleteAll();
        submissionRepository.deleteAll();
        assignmentRepository.deleteAll();
        attachmentRepository.deleteAll();
    }

    @Test
    void upload_disallowedType_returns400() throws Exception {
        MockMultipartFile script = new MockMultipartFile(
                "file", "run.sh", "text/x-shellscript", "#!/bin/sh".getBytes(StandardCharsets.UTF_8));

        mvc.perform(multipart("/api/v1/files")
                        .file(script)
                        .header(HttpHeaders.AUTHORIZATION, auth.bearer(RoleName.TEACHER)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value(containsString("Unsupported file type")));
    }

    @Test
    void uploadDownloadAndDelete_asTeacher_flow() throws Exception {
        String teacherBearer = auth.bearer(RoleName.TEACHER);
        String otherTeacherBearer = auth.bearer(RoleName.TEACHER);
        String studentBearer = auth.bearer(RoleName.STUDENT);

        MockMultipartFile pdf = new MockMultipartFile(
                "file", "lab-sheet.pdf", "application/pdf", "hello-pdf".getBytes(StandardCharsets.UTF_8));

        // Student cannot upload
        mvc.perform(multipart("/api/v1/files")
                        .file(pdf)
                        .header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isForbidden());

        String uploadedJson = mvc.perform(multipart("/api/v1/files")
                        .file(pdf)
                        .header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isCreated())
                .andExpect(header().exists(HttpHeaders.LOCATION))
                .andExpect(jsonPath("$.name").value("lab-sheet.pdf"))
                .andExpect(jsonPath("$.size").value(9))
                .andReturn().getResponse().getContentAsString();

        Integer fileId = JsonPath.read(uploadedJson, "$.id");
        String url = JsonPath.read(uploadedJson, "$.url");

        // Any authenticated user can download
        mvc.perform(get(url).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION, containsString("lab-sheet.pdf")))
                .andExpect(content().bytes("hello-pdf".getBytes(StandardCharsets.UTF_8)));

        // Non-uploader teacher cannot delete
        mvc.perform(delete("/api/v1/files/" + fileId).header(HttpHeaders.AUTHORIZATION, otherTeacherBearer))
                .andExpect(status().isForbidden());

        // Uploader deletes successfully
        mvc.perform(delete("/api/v1/files/" + fileId).header(HttpHeaders.AUTHORIZATION, teacherBearer))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/v1/files/" + fileId).header(HttpHeaders.AUTHORIZATION, studentBearer))
                .andExpect(status().isNotFound());
    }
}
