package com.assistant.controller;

import com.assistant.IntegrationTest;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class WorkspaceControllerTests extends IntegrationTest {

    @Test
    void creatorBecomesAdmin() throws Exception {
        String bearer = newUserBearer(uniqueEmail());
        mockMvc.perform(post("/api/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"Platform team\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").isNotEmpty())
                .andExpect(jsonPath("$.name").value("Platform team"))
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    void listShowsOnlyMyWorkspaces() throws Exception {
        String alice = newUserBearer(uniqueEmail());
        String bob = newUserBearer(uniqueEmail());
        createWorkspace(alice, "Alice's team");
        createWorkspace(bob, "Bob's team");

        mockMvc.perform(get("/api/workspaces").header(HttpHeaders.AUTHORIZATION, alice))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].name").value("Alice's team"));
    }

    @Test
    void adminAddsMemberWhoThenSeesTheWorkspace() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String memberEmail = uniqueEmail();
        String member = newUserBearer(memberEmail);
        String workspaceId = createWorkspace(admin, "Shared");

        addMember(admin, workspaceId, memberEmail)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(memberEmail))
                .andExpect(jsonPath("$.role").value("MEMBER"));

        mockMvc.perform(get("/api/workspaces").header(HttpHeaders.AUTHORIZATION, member))
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].id").value(workspaceId))
                .andExpect(jsonPath("$[0].role").value("MEMBER"));
        mockMvc.perform(get("/api/workspaces/" + workspaceId + "/members").header(HttpHeaders.AUTHORIZATION, member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)));
    }

    @Test
    void memberCannotAddMembers() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String memberEmail = uniqueEmail();
        String member = newUserBearer(memberEmail);
        String workspaceId = createWorkspace(admin, "Shared");
        addMember(admin, workspaceId, memberEmail).andExpect(status().isCreated());

        String thirdEmail = uniqueEmail();
        register(thirdEmail);
        addMember(member, workspaceId, thirdEmail)
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
    }

    @Test
    void outsiderGetsNotFoundForSomeoneElsesWorkspace() throws Exception {
        String admin = newUserBearer(uniqueEmail());
        String outsiderEmail = uniqueEmail();
        String outsider = newUserBearer(outsiderEmail);
        String workspaceId = createWorkspace(admin, "Private");

        mockMvc.perform(get("/api/workspaces/" + workspaceId + "/members").header(HttpHeaders.AUTHORIZATION, outsider))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
        addMember(outsider, workspaceId, outsiderEmail)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("WORKSPACE_NOT_FOUND"));
    }

    @Test
    void addingUnknownEmailOrExistingMemberFails() throws Exception {
        String adminEmail = uniqueEmail();
        String admin = newUserBearer(adminEmail);
        String workspaceId = createWorkspace(admin, "Team");

        addMember(admin, workspaceId, uniqueEmail())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("USER_NOT_FOUND"));
        addMember(admin, workspaceId, adminEmail)
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("ALREADY_A_MEMBER"));
    }

    private String createWorkspace(String bearer, String name) throws Exception {
        String body = mockMvc.perform(post("/api/workspaces")
                        .header(HttpHeaders.AUTHORIZATION, bearer)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\": \"" + name + "\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.id");
    }

    private org.springframework.test.web.servlet.ResultActions addMember(String bearer, String workspaceId,
                                                                          String email) throws Exception {
        return mockMvc.perform(post("/api/workspaces/" + workspaceId + "/members")
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"email\": \"" + email + "\"}"));
    }
}
