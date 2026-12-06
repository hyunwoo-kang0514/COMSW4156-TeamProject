package com.studymate;

// AI-generated (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.studymate.domain.StudyGroup;
import com.studymate.repository.StudyGroupRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Internal integration tests for POST /api/leave. Integrates the real {@code ApiController} with
 * {@code StudyMateApiService}, {@code StudentService} and {@code StudyGroupService}, the JPA
 * repositories, Jackson request binding, and the H2 database. Nothing is mocked: every student and
 * group is created through POST /api/students, POST /api/groups and POST /api/join. Partition IDs
 * (L*) match {@code LeaveStudyGroupControllerTest} and the README table. Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class LeaveGroupIntegrationTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired private MockMvc mockMvc;
  @Autowired private StudyGroupRepository studyGroupRepository;
  @Autowired private EntityManager entityManager;

  /** Group creator: owns the group and stays a member. */
  private JsonNode owner;

  /** Second client: joins the owner's group, then leaves it. */
  private JsonNode member;

  private long groupId;

  @BeforeEach
  void setUp() throws Exception {
    owner = register("it-owner");
    member = register("it-member");
    groupId = createGroup(owner, 3);
    join(member, groupId).andExpect(status().isOk()).andExpect(jsonPath("$.numMembers").value(2));
  }

  /** L1-L3: requests rejected before any lookup or change. */
  @Nested
  class Rejected {

    /** L1: X-API-KEY not issued to any student -> 401. */
    @Test
    void unknownKeyReturnsUnauthorized() throws Exception {
      leave("not-a-real-key", body(id(member), groupId)).andExpect(status().isUnauthorized());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L1 (B): empty X-API-KEY value -> 401. */
    @Test
    void blankKeyReturnsUnauthorized() throws Exception {
      leave("", body(id(member), groupId)).andExpect(status().isUnauthorized());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L2: no X-API-KEY header at all -> 400 from Spring before the handler runs. */
    @Test
    void missingKeyHeaderReturnsBadRequest() throws Exception {
      mockMvc
          .perform(
              post("/api/leave")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(body(id(member), groupId)))
          .andExpect(status().isBadRequest());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L3a-L3d: missing body, missing studentId, missing groupId, or empty object -> 400. */
    @ParameterizedTest(name = "body: {0}")
    @ValueSource(strings = {"", "{}", "{\"groupId\":1}", "{\"studentId\":1}"})
    void missingFieldsReturnBadRequest(String requestBody) throws Exception {
      leave(key(member), requestBody).andExpect(status().isBadRequest());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L3e: malformed JSON or a non-numeric id -> 400 from Spring. */
    @ParameterizedTest(name = "body: {0}")
    @ValueSource(strings = {"{", "{\"studentId\":\"abc\",\"groupId\":1}", "[]"})
    void unreadableBodyReturnsBadRequest(String requestBody) throws Exception {
      leave(key(member), requestBody).andExpect(status().isBadRequest());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L9: body sent as text/plain -> 415. */
    @Test
    void nonJsonContentTypeReturnsUnsupportedMediaType() throws Exception {
      mockMvc
          .perform(
              post("/api/leave")
                  .header("X-API-KEY", key(member))
                  .contentType(MediaType.TEXT_PLAIN)
                  .content(body(id(member), groupId)))
          .andExpect(status().isUnsupportedMediaType());
      assertMembers(groupId, "it-owner", "it-member");
    }
  }

  /** L4-L6: ids that do not resolve, and keys that belong to someone else. */
  @Nested
  class LookupAndOwnership {

    /** L4: unknown student id; boundaries -1, 0 and Long.MAX_VALUE -> 404. */
    @ParameterizedTest(name = "studentId {0}")
    @ValueSource(longs = {-1L, 0L, Long.MAX_VALUE})
    void unknownStudentReturnsNotFound(long studentId) throws Exception {
      leave(key(member), body(studentId, groupId)).andExpect(status().isNotFound());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L4: the id one past the newest student (B) -> 404. */
    @Test
    void studentIdJustAboveNewestReturnsNotFound() throws Exception {
      leave(key(member), body(id(member) + 1, groupId)).andExpect(status().isNotFound());
    }

    /** L5: unknown group id; boundaries -1, 0, newest + 1 and Long.MAX_VALUE -> 404. */
    @ParameterizedTest(name = "groupId offset {0}")
    @ValueSource(longs = {-1L, 0L, 1L, Long.MAX_VALUE})
    void unknownGroupReturnsNotFound(long candidate) throws Exception {
      long unknownGroupId = candidate == 1L ? groupId + 1 : candidate;
      leave(key(member), body(id(member), unknownGroupId)).andExpect(status().isNotFound());
      assertMembers(groupId, "it-owner", "it-member");
    }

    /**
     * L6, two clients: the owner (a different, valid key) tries to remove the member -> 403, and
     * the member is still in the group when read back.
     */
    @Test
    void ownerCannotRemoveAnotherStudent() throws Exception {
      leave(key(owner), body(id(member), groupId)).andExpect(status().isForbidden());
      assertMembers(groupId, "it-owner", "it-member");
    }
  }

  /** L7, L8, L10: accepted requests and what is stored afterwards. */
  @Nested
  class Accepted {

    /**
     * L8, two clients and persistence: the member leaves with their own key, the change is read
     * back from the database after clearing the persistence context, and the owner's next request
     * (an idempotent join on their own group) sees the member gone.
     */
    @Test
    void memberLeavesAndOtherClientSeesIt() throws Exception {
      leave(key(member), body(id(member), groupId))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.groupId").value(groupId))
          .andExpect(jsonPath("$.numMembers").value(1))
          .andExpect(jsonPath("$.memberIds.length()").value(1))
          .andExpect(jsonPath("$.memberIds[0]").value("it-owner"));

      assertMembers(groupId, "it-owner");

      join(owner, groupId)
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.numMembers").value(1))
          .andExpect(jsonPath("$.memberIds[0]").value("it-owner"));
    }

    /** L7: leaving again is idempotent -> 200, nothing changes in the stored group. */
    @Test
    void repeatLeaveIsIdempotent() throws Exception {
      leave(key(member), body(id(member), groupId)).andExpect(status().isOk());

      leave(key(member), body(id(member), groupId))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.numMembers").value(1));

      assertMembers(groupId, "it-owner");
    }

    /** L7: a registered student who never joined -> 200, group unchanged. */
    @Test
    void neverJoinedReturnsGroupUnchanged() throws Exception {
      JsonNode outsider = register("it-outsider");

      leave(key(outsider), body(id(outsider), groupId))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.numMembers").value(2));

      assertMembers(groupId, "it-owner", "it-member");
    }

    /** L10 (B): the last member leaves -> 200, the group is kept with 0 members. */
    @Test
    void lastMemberLeavesGroupIsKept() throws Exception {
      leave(key(member), body(id(member), groupId)).andExpect(status().isOk());

      leave(key(owner), body(id(owner), groupId))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.numMembers").value(0))
          .andExpect(jsonPath("$.memberIds.length()").value(0));

      assertMembers(groupId);
    }

    /**
     * L8 + join (B): leaving a full group (3 of 3) frees a seat, so a student who was turned away
     * can now join.
     */
    @Test
    void leavingFullGroupFreesSeat() throws Exception {
      JsonNode third = register("it-third");
      JsonNode fourth = register("it-fourth");
      join(third, groupId).andExpect(status().isOk()).andExpect(jsonPath("$.numMembers").value(3));
      join(fourth, groupId).andExpect(status().isBadRequest());

      leave(key(member), body(id(member), groupId)).andExpect(status().isOk());

      join(fourth, groupId).andExpect(status().isOk()).andExpect(jsonPath("$.numMembers").value(3));
      assertMembers(groupId, "it-owner", "it-third", "it-fourth");
    }
  }

  /** Reads the group from the database (not the persistence context) and checks its members. */
  private void assertMembers(long id, String... expectedMembers) {
    entityManager.flush();
    entityManager.clear();
    StudyGroup stored = studyGroupRepository.findById(id).orElseThrow();
    assertThat(stored.getMemberIds()).containsExactly(expectedMembers);
    assertThat(stored.getNumMembers()).isEqualTo(expectedMembers.length);
  }

  private JsonNode register(String studentId) throws Exception {
    String request =
        JSON.createObjectNode()
            .put("studentId", studentId)
            .put("name", "Student " + studentId)
            .put("email", studentId + "@example.com")
            .put("school", "Columbia")
            .put("major", "Computer Science")
            .put("year", 3)
            .toString();
    String response =
        mockMvc
            .perform(
                post("/api/students").contentType(MediaType.APPLICATION_JSON).content(request))
            .andExpect(status().isCreated())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JSON.readTree(response);
  }

  private long createGroup(JsonNode creator, int maxMembers) throws Exception {
    String request =
        """
        {"creatorStudentId":%d,"name":"Leave IT group","course":"COMS4156",
         "maxMembers":%d,"meetingMode":"ONLINE","studyStyles":["DISCUSSION"],
         "schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
        """
            .formatted(id(creator), maxMembers);
    String response =
        mockMvc
            .perform(
                post("/api/groups")
                    .header("X-API-KEY", key(creator))
                    .contentType(MediaType.APPLICATION_JSON)
                    .content(request))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    return JSON.readTree(response).get("groupId").asLong();
  }

  private ResultActions join(JsonNode student, long targetGroupId) throws Exception {
    return mockMvc.perform(
        post("/api/join")
            .header("X-API-KEY", key(student))
            .contentType(MediaType.APPLICATION_JSON)
            .content(body(id(student), targetGroupId)));
  }

  private ResultActions leave(String apiKey, String requestBody) throws Exception {
    return mockMvc.perform(
        post("/api/leave")
            .header("X-API-KEY", apiKey)
            .contentType(MediaType.APPLICATION_JSON)
            .content(requestBody));
  }

  private static String body(long studentId, long targetGroupId) {
    return "{\"studentId\":" + studentId + ",\"groupId\":" + targetGroupId + "}";
  }

  private static long id(JsonNode student) {
    return student.get("id").asLong();
  }

  private static String key(JsonNode student) {
    return student.get("apiKey").asString();
  }
}
