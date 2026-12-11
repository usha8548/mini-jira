package com.minijira;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.minijira.domain.IssueActivityLogEntity;
import com.minijira.domain.IssueEntity;
import com.minijira.domain.IssuePriority;
import com.minijira.domain.IssueStatus;
import com.minijira.domain.OrganizationEntity;
import com.minijira.domain.OrganizationMemberEntity;
import com.minijira.domain.OrganizationRole;
import com.minijira.domain.ProjectEntity;
import com.minijira.domain.UserEntity;
import com.minijira.repository.IssueActivityLogRepository;
import com.minijira.repository.IssueRepository;
import com.minijira.repository.OrganizationMemberRepository;
import com.minijira.repository.OrganizationInvitationRepository;
import com.minijira.repository.OrganizationRepository;
import com.minijira.repository.ProjectRepository;
import com.minijira.repository.UserRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MiniJiraIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private OrganizationRepository organizationRepository;

    @Autowired
    private OrganizationMemberRepository memberRepository;

    @Autowired
    private OrganizationInvitationRepository invitationRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private IssueRepository issueRepository;

    @Autowired
    private IssueActivityLogRepository activityLogRepository;

    private OrganizationEntity acmeOrg;
    private OrganizationEntity novaOrg;
    private ProjectEntity acmeProject;
    private ProjectEntity novaProject;
    private UserEntity ownerUser;
    private UserEntity memberUser;
    private UserEntity viewerUser;
    private UserEntity outsiderUser;
    private IssueEntity backlogIssue;

    @BeforeEach
    void setUp() {
        activityLogRepository.deleteAll();
        invitationRepository.deleteAll();
        issueRepository.deleteAll();
        projectRepository.deleteAll();
        memberRepository.deleteAll();
        organizationRepository.deleteAll();
        userRepository.deleteAll();

        acmeOrg = new OrganizationEntity();
        acmeOrg.setName("Acme Corp");
        acmeOrg.setSlug("acme");
        acmeOrg = organizationRepository.save(acmeOrg);

        novaOrg = new OrganizationEntity();
        novaOrg.setName("Nova Labs");
        novaOrg.setSlug("nova");
        novaOrg = organizationRepository.save(novaOrg);

        ownerUser = createUser("owner@acme.dev", "Owner User", "SecretPass123!");
        memberUser = createUser("member@acme.dev", "Member User", "SecretPass123!");
        viewerUser = createUser("viewer@acme.dev", "Viewer User", "SecretPass123!");
        outsiderUser = createUser("outsider@nova.dev", "Outsider User", "SecretPass123!");

        addMember(acmeOrg, ownerUser, OrganizationRole.OWNER);
        addMember(acmeOrg, memberUser, OrganizationRole.MEMBER);
        addMember(acmeOrg, viewerUser, OrganizationRole.VIEWER);
        addMember(novaOrg, outsiderUser, OrganizationRole.OWNER);

        acmeProject = new ProjectEntity();
        acmeProject.setOrganization(acmeOrg);
        acmeProject.setKeyCode("ACME");
        acmeProject.setName("Acme Core");
        acmeProject = projectRepository.save(acmeProject);

        novaProject = new ProjectEntity();
        novaProject.setOrganization(novaOrg);
        novaProject.setKeyCode("NOVA");
        novaProject.setName("Nova Portal");
        novaProject = projectRepository.save(novaProject);

        backlogIssue = new IssueEntity();
        backlogIssue.setOrganizationId(acmeOrg.getId());
        backlogIssue.setProjectId(acmeProject.getId());
        backlogIssue.setIssueNumber(1);
        backlogIssue.setTitle("Initial backlog issue");
        backlogIssue.setStatus(IssueStatus.BACKLOG);
        backlogIssue.setReporter(memberUser);
        backlogIssue = issueRepository.save(backlogIssue);
    }

    @Test
    void registerAndLoginIssueJwtToken() throws Exception {
        String registerPayload = """
                {
                  "email": "newuser@acme.dev",
                  "fullName": "New User",
                  "password": "Password123!"
                }
                """;

        mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registerPayload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.user.email").value("newuser@acme.dev"))
                .andExpect(jsonPath("$.user.fullName").value("New User"));

        String loginPayload = """
                {
                  "email": "newuser@acme.dev",
                  "password": "Password123!"
                }
                """;

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginPayload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.user.email").value("newuser@acme.dev"));
    }

    @Test
    void missingTokenReturns401WithConsistentJsonError() throws Exception {
        String url = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId() + "/issues";

        mockMvc.perform(get(url))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").isNotEmpty())
                .andExpect(jsonPath("$.path").value(url));
    }

    @Test
    void createOrganizationAssignsCreatorAsOwnerAndMakesSlugUnique() throws Exception {
        String token = loginAndGetToken("member@acme.dev", "SecretPass123!");

        MvcResult firstResult = mockMvc.perform(post("/api/orgs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Product Team"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("Product Team"))
                .andExpect(jsonPath("$.slug").value("product-team"))
                .andExpect(jsonPath("$.role").value("OWNER"))
                .andReturn();

        JsonNode first = objectMapper.readTree(firstResult.getResponse().getContentAsString());
        String membersUrl = "/api/orgs/" + first.get("id").asLong() + "/members";
        mockMvc.perform(get(membersUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].role").value("OWNER"))
                .andExpect(jsonPath("$[0].email").value("member@acme.dev"));

        mockMvc.perform(post("/api/orgs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Product Team"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.slug").value("product-team-2"))
                .andExpect(jsonPath("$.role").value("OWNER"));
    }

    @Test
    void ownerCanCreateProjectAndDuplicateProjectKeyConflicts() throws Exception {
        String ownerToken = loginAndGetToken("owner@acme.dev", "SecretPass123!");
        String url = "/api/orgs/" + acmeOrg.getId() + "/projects";
        mockMvc.perform(post(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"keyCode":"OPS","name":"Operations","description":"Ops work"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.keyCode").value("OPS"))
                .andExpect(jsonPath("$.name").value("Operations"));
        mockMvc.perform(post(url)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"keyCode":"ops","name":"Duplicate"}
                                """))
                .andExpect(status().isConflict());
    }

    @Test
    void ownerCanCreateInvitationAndInvitedUserCanAcceptItOnlyOnce() throws Exception {
        String ownerToken = loginAndGetToken("owner@acme.dev", "SecretPass123!");
        String invitationUrl = "/api/orgs/" + acmeOrg.getId() + "/invitations";
        MvcResult created = mockMvc.perform(post(invitationUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"outsider@nova.dev","role":"MEMBER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("outsider@nova.dev"))
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.expiresAt").isNotEmpty())
                .andReturn();
        String token = objectMapper.readTree(created.getResponse().getContentAsString()).get("token").asText();
        String outsiderToken = loginAndGetToken("outsider@nova.dev", "SecretPass123!");

        mockMvc.perform(post("/api/org-invitations/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("token", token))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"))
                .andExpect(jsonPath("$.email").value("outsider@nova.dev"));

        mockMvc.perform(post("/api/org-invitations/accept")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of("token", token))))
                .andExpect(status().isNotFound());
    }

    @Test
    void ownerCanAddUpdateAndRemoveOrganizationMembersButMemberCannotManageThem() throws Exception {
        String ownerToken = loginAndGetToken("owner@acme.dev", "SecretPass123!");
        String memberUrl = "/api/orgs/" + acmeOrg.getId() + "/members";
        mockMvc.perform(post(memberUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"outsider@nova.dev","role":"VIEWER"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("VIEWER"));

        mockMvc.perform(patch(memberUrl + "/" + outsiderUser.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"MEMBER"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.role").value("MEMBER"));

        mockMvc.perform(delete(memberUrl + "/" + outsiderUser.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + ownerToken))
                .andExpect(status().isNoContent());

        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        mockMvc.perform(post(memberUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email":"outsider@nova.dev","role":"VIEWER"}
                                """))
                .andExpect(status().isForbidden());
    }

    @Test
    void createOrganizationRejectsBlankName() throws Exception {
        String token = loginAndGetToken("member@acme.dev", "SecretPass123!");
        mockMvc.perform(post("/api/orgs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "   "}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void viewerCannotCreateOrUpdateIssueAndCrossTenantAccessReturns403() throws Exception {
        String viewerToken = loginAndGetToken("viewer@acme.dev", "SecretPass123!");
        String outsiderToken = loginAndGetToken("outsider@nova.dev", "SecretPass123!");

        String issuesUrl = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId() + "/issues";

        // VIEWER can read issues
        mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk());

        // VIEWER cannot create an issue
        mockMvc.perform(post(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Viewer attempt"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value(issuesUrl));

        // VIEWER cannot update an issue
        String issueUrl = issuesUrl + "/" + backlogIssue.getId();
        mockMvc.perform(patch(issueUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Updated by viewer"}
                                """))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value(issueUrl));

        // User from another organization receives 403 Forbidden
        mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + outsiderToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403))
                .andExpect(jsonPath("$.error").value("Forbidden"))
                .andExpect(jsonPath("$.path").value(issuesUrl));

        // Member of Acme cannot access Nova's projects
        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        String novaIssuesUrl = "/api/orgs/" + novaOrg.getId() + "/projects/" + novaProject.getId() + "/issues";
        mockMvc.perform(get(novaIssuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void invalidStatusTransitionReturns409Conflict() throws Exception {
        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        String statusUrl = "/api/orgs/" + acmeOrg.getId()
                + "/projects/" + acmeProject.getId()
                + "/issues/" + backlogIssue.getId() + "/status";

        mockMvc.perform(patch(statusUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "DONE"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.timestamp").isNotEmpty())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.error").value("Conflict"))
                .andExpect(jsonPath("$.message").value("Invalid status transition from BACKLOG to DONE"))
                .andExpect(jsonPath("$.path").value(statusUrl));
    }

    @Test
    void validStatusChangePersistsIssueActivityLogEntry() throws Exception {
        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        String statusUrl = "/api/orgs/" + acmeOrg.getId()
                + "/projects/" + acmeProject.getId()
                + "/issues/" + backlogIssue.getId() + "/status";

        mockMvc.perform(patch(statusUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"status": "TODO"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("TODO"));

        List<IssueActivityLogEntity> logs =
                activityLogRepository.findAllByIssueIdOrderByCreatedAtDescIdDesc(backlogIssue.getId());
        assertThat(logs).hasSize(1);
        IssueActivityLogEntity entry = logs.getFirst();
        assertThat(entry.getActionType()).isEqualTo("STATUS_CHANGED");
        assertThat(entry.getOldValue()).isEqualTo("BACKLOG");
        assertThat(entry.getNewValue()).isEqualTo("TODO");
        assertThat(entry.getActor().getId()).isEqualTo(memberUser.getId());

        String activityUrl = "/api/orgs/" + acmeOrg.getId()
                + "/projects/" + acmeProject.getId()
                + "/issues/" + backlogIssue.getId() + "/activity";
        mockMvc.perform(get(activityUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].actionType").value("STATUS_CHANGED"))
                .andExpect(jsonPath("$[0].oldValue").value("BACKLOG"))
                .andExpect(jsonPath("$[0].newValue").value("TODO"));
    }

    @Test
    void issueFieldEditsAreRecordedInActivityHistory() throws Exception {
        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        String issueUrl = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId()
                + "/issues/" + backlogIssue.getId();
        mockMvc.perform(patch(issueUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title":"Updated backlog title","priority":"HIGH","version":0}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.title").value("Updated backlog title"))
                .andExpect(jsonPath("$.priority").value("HIGH"));

        List<IssueActivityLogEntity> logs =
                activityLogRepository.findAllByIssueIdOrderByCreatedAtDescIdDesc(backlogIssue.getId());
        assertThat(logs).extracting(IssueActivityLogEntity::getActionType)
                .contains("TITLE_CHANGED", "PRIORITY_CHANGED");
    }

    @Test
    void filterIssuesByStatusPriorityAndAssignee() throws Exception {
        createSampleIssue(2, "Auth bug", "Fix token check", IssueStatus.IN_PROGRESS, IssuePriority.URGENT, memberUser);
        createSampleIssue(3, "Docs update", "Update README", IssueStatus.IN_PROGRESS, IssuePriority.LOW, viewerUser);
        createSampleIssue(4, "Cache tuning", "Tune Redis", IssueStatus.TODO, IssuePriority.URGENT, memberUser);

        String viewerToken = loginAndGetToken("viewer@acme.dev", "SecretPass123!");
        String issuesUrl = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId() + "/issues";

        mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .param("status", "IN_PROGRESS")
                        .param("priority", "URGENT")
                        .param("assigneeId", memberUser.getId().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(1))
                .andExpect(jsonPath("$.items[0].title").value("Auth bug"))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void searchQueryMatchesTitleAndDescriptionCaseInsensitively() throws Exception {
        createSampleIssue(2, "OAuth2 Callback Fix", "Handle state param", IssueStatus.TODO, IssuePriority.HIGH, null);
        createSampleIssue(3, "UI Polish", "Integrate oauth token refresh", IssueStatus.TODO, IssuePriority.MEDIUM, null);
        createSampleIssue(4, "Database Index", "Add composite index", IssueStatus.TODO, IssuePriority.LOW, null);

        String viewerToken = loginAndGetToken("viewer@acme.dev", "SecretPass123!");
        String issuesUrl = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId() + "/issues";

        mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken)
                        .param("q", "oAuTh"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(2))
                .andExpect(jsonPath("$.items[0].issueNumber").value(3))
                .andExpect(jsonPath("$.items[1].issueNumber").value(2))
                .andExpect(jsonPath("$.hasMore").value(false));
    }

    @Test
    void cursorPaginationReturnsPagesWithoutDuplicatesAndCapsLimitAt50() throws Exception {
        List<IssueEntity> bulk = new ArrayList<>();
        for (int n = 2; n <= 55; n++) {
            IssueEntity issue = new IssueEntity();
            issue.setOrganizationId(acmeOrg.getId());
            issue.setProjectId(acmeProject.getId());
            issue.setIssueNumber(n);
            issue.setTitle("Issue #" + n);
            issue.setStatus(IssueStatus.BACKLOG);
            issue.setPriority(IssuePriority.MEDIUM);
            issue.setReporter(memberUser);
            bulk.add(issue);
        }
        issueRepository.saveAll(bulk);

        String memberToken = loginAndGetToken("member@acme.dev", "SecretPass123!");
        String issuesUrl = "/api/orgs/" + acmeOrg.getId() + "/projects/" + acmeProject.getId() + "/issues";

        // Request limit > 50 should cap at 50 items
        MvcResult cappedResult = mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .param("limit", "100"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(50))
                .andExpect(jsonPath("$.hasMore").value(true))
                .andExpect(jsonPath("$.nextCursor").isNotEmpty())
                .andReturn();

        JsonNode page1 = objectMapper.readTree(cappedResult.getResponse().getContentAsString());
        String nextCursor = page1.get("nextCursor").asText();

        Set<Long> seenIds = new HashSet<>();
        page1.get("items").forEach(node -> seenIds.add(node.get("id").asLong()));

        // Remaining 5 items on second page
        MvcResult page2Result = mockMvc.perform(get(issuesUrl)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + memberToken)
                        .param("limit", "10")
                        .param("cursor", nextCursor))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items.length()").value(5))
                .andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.nextCursor").isEmpty())
                .andReturn();

        JsonNode page2 = objectMapper.readTree(page2Result.getResponse().getContentAsString());
        page2.get("items").forEach(node -> seenIds.add(node.get("id").asLong()));
        assertThat(seenIds).hasSize(55);
    }

    @Test
    void staticFrontendAssetsArePublicWhileOrgEndpointsRemainProtected() throws Exception {
        mockMvc.perform(get("/index.html"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/styles.css"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/app.js"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/orgs"))
                .andExpect(status().isUnauthorized());

        String viewerToken = loginAndGetToken("viewer@acme.dev", "SecretPass123!");
        mockMvc.perform(get("/api/orgs")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + viewerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].slug").value("acme"))
                .andExpect(jsonPath("$[0].role").value("VIEWER"));
    }

    private IssueEntity createSampleIssue(
            int issueNumber,
            String title,
            String description,
            IssueStatus status,
            IssuePriority priority,
            UserEntity assignee) {
        IssueEntity issue = new IssueEntity();
        issue.setOrganizationId(acmeOrg.getId());
        issue.setProjectId(acmeProject.getId());
        issue.setIssueNumber(issueNumber);
        issue.setTitle(title);
        issue.setDescription(description);
        issue.setStatus(status);
        issue.setPriority(priority);
        issue.setReporter(memberUser);
        issue.setAssignee(assignee);
        return issueRepository.save(issue);
    }

    private UserEntity createUser(String email, String fullName, String rawPassword) {
        UserEntity user = new UserEntity();
        user.setEmail(email);
        user.setFullName(fullName);
        user.setPasswordHash(passwordEncoder.encode(rawPassword));
        return userRepository.save(user);
    }

    private void addMember(OrganizationEntity org, UserEntity user, OrganizationRole role) {
        OrganizationMemberEntity member = new OrganizationMemberEntity();
        member.setOrganization(org);
        member.setUser(user);
        member.setRole(role);
        memberRepository.save(member);
    }

    private String loginAndGetToken(String email, String password) throws Exception {
        String body = objectMapper.writeValueAsString(new LoginPayload(email, password));
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("accessToken").asText();
    }

    private record LoginPayload(String email, String password) {
    }
}
