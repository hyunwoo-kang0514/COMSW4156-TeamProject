package com.studymate;

// AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah. See README "AI Documentation".

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.studymate.domain.Preference;
import com.studymate.repository.PreferenceRepository;
import jakarta.persistence.EntityManager;
import java.time.DayOfWeek;
import java.time.LocalTime;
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
import tools.jackson.databind.node.ObjectNode;

/**
 * Internal integration tests for the study preference endpoints (POST /api/, PUT /api/{id}, GET
 * /api/{id}).
 *
 * <p>What is integrated: the real {@code ApiController}, {@code StudyMateApiService}, {@code
 * StudentService} and {@code PreferenceService}, Jackson request binding and the JPA repositories,
 * against the H2 database from src/test/resources/application.properties. The last test also runs
 * {@code StudyGroupService} and {@code MatchingService} to show that a stored preference is what
 * GET /api/find matches on. Nothing is mocked: students are created through POST /api/students
 * and groups through POST /api/groups. The scenarios reuse the partition IDs of {@code
 * PreferenceControllerTest} (PA*) and {@code PreferenceServiceTest} (PS*). Each test rolls back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class PreferenceIntegrationTest {

  private static final JsonMapper JSON = JsonMapper.builder().build();

  @Autowired private MockMvc mockMvc;
  @Autowired private PreferenceRepository preferenceRepository;
  @Autowired private EntityManager entityManager;

  /** First client: owns the preference under test. */
  private JsonNode alice;

  /** Second client: a different registered student with his own API key. */
  private JsonNode bob;

  /**
   * Preferences already in the shared H2 database (FindJoinIntegrationTest commits its own), so
   * counts are checked relative to this.
   */
  private long preferencesBefore;

  @BeforeEach
  void setUp() throws Exception {
    alice = register("pref-it-alice");
    bob = register("pref-it-bob");
    preferencesBefore = preferenceRepository.count();
  }

  /** POST /api/. */
  @Nested
  class Create {

    /** PA2 / PS1: valid preference with the own key -> 201, stored, readable by a second call. */
    @Test
    void validPreferenceIsStoredAndReadBack() throws Exception {
      create(key(alice), preference(id(alice)).toString())
          .andExpect(status().isCreated())
          .andExpect(jsonPath("$.id").value(id(alice)))
          .andExpect(jsonPath("$.course").value("COMS4156-IT"))
          .andExpect(jsonPath("$.meetingMode").value("ONLINE"));

      read(key(alice), id(alice))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.preferredGroupSize").value(3))
          .andExpect(jsonPath("$.studyStyles[0]").value("Collaborative"));
      Preference stored = stored(id(alice));
      assertThat(stored.getCourse()).isEqualTo("COMS4156-IT");
      assertThat(stored.getAvailableTimes()).hasSize(1);
      assertThat(stored.getAvailableTimes().get(0).getDay()).isEqualTo(DayOfWeek.MONDAY);
      assertThat(stored.getAvailableTimes().get(0).getStartTime()).isEqualTo(LocalTime.of(14, 0));
    }

    /** PS2: saving twice replaces the one preference instead of adding a second. */
    @Test
    void savingAgainReplacesTheOnePreference() throws Exception {
      create(key(alice), preference(id(alice)).toString()).andExpect(status().isCreated());
      ObjectNode second = preference(id(alice)).put("course", "MATH2000-IT");

      create(key(alice), second.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getCourse()).isEqualTo("MATH2000-IT");
      assertPreferencesAdded(1);
    }

    /** PS5b: course trimmed; lengths 1 (B) and 255 (B) accepted. */
    @ParameterizedTest(name = "course length {0}")
    @ValueSource(ints = {1, 255})
    void courseAtLengthBoundariesIsAccepted(int length) throws Exception {
      String course = "c".repeat(length);
      ObjectNode body = preference(id(alice)).put("course", " " + course + " ");

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getCourse()).isEqualTo(course);
    }

    /** PS7a: preferred group size 2 (B lowest), 3 and 5 (B highest) accepted. */
    @ParameterizedTest(name = "size {0}")
    @ValueSource(ints = {2, 3, 5})
    void groupSizeInRangeIsAccepted(int size) throws Exception {
      ObjectNode body = preference(id(alice)).put("preferredGroupSize", size);

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getPreferredGroupSize()).isEqualTo(size);
    }

    /**
     * PA4 / PS5-PS9: invalid values -> 400 and nothing stored. Each case replaces one field of a
     * valid preference: "field=json".
     */
    @ParameterizedTest(name = "{0}")
    @ValueSource(
        strings = {
          "course=\" \"",
          "course=null",
          "meetingMode=\"online\"",
          "meetingMode=\"REMOTE\"",
          "meetingMode=\"any\"",
          "preferredGroupSize=1",
          "preferredGroupSize=0",
          "preferredGroupSize=6",
          "studyStyles=[]",
          "studyStyles=[\"Flashcards\",\"flashcards\"]",
          "studyStyles=[\" \"]",
          "studyStyles=[\"focus\"]",
          "studyStyles=[\"Independant\"]"
        })
    void invalidValueReturnsBadRequestAndStoresNothing(String change) throws Exception {
      create(key(alice), withChange(preference(id(alice)), change).toString())
          .andExpect(status().isBadRequest());

      assertNoPreference(id(alice));
    }

    /** PS8a: study styles in any letter case are accepted and stored as sent, only trimmed. */
    @Test
    void studyStylesAreStoredAsSent() throws Exception {
      ObjectNode body = preference(id(alice));
      body.set("studyStyles", JSON.readTree("[\"DISCUSSION\",\" practice \"]"));

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getStudyStyles()).containsExactly("DISCUSSION", "practice");
    }

    /** PS9b: time slots are not limited; overlapping or reversed slots and none are stored. */
    @ParameterizedTest(name = "availableTimes {0}")
    @ValueSource(
        strings = {
          "[]",
          "[{\"day\":\"MONDAY\",\"startTime\":\"16:00\",\"endTime\":\"14:00\"}]",
          "[{\"day\":\"MONDAY\",\"startTime\":\"14:00\",\"endTime\":\"15:00\"},"
              + "{\"day\":\"MONDAY\",\"startTime\":\"14:59\",\"endTime\":\"16:00\"}]"
        })
    void timeSlotsAreNotLimited(String times) throws Exception {
      ObjectNode body = preference(id(alice));
      body.set("availableTimes", JSON.readTree(times));

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getAvailableTimes()).hasSize(JSON.readTree(times).size());
    }

    /** PS6a: meeting mode ANY is accepted and stored. */
    @Test
    void anyMeetingModeIsAccepted() throws Exception {
      ObjectNode body = preference(id(alice)).put("meetingMode", "ANY");

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getMeetingMode()).isEqualTo("ANY");
    }

    /** PS9a: a slot from 00:00 to 23:59 (B: the whole 24-hour day) is accepted. */
    @Test
    void wholeDaySlotIsAccepted() throws Exception {
      ObjectNode body = preference(id(alice));
      body.set(
          "availableTimes",
          JSON.readTree("[{\"day\":\"SUNDAY\",\"startTime\":\"00:00\",\"endTime\":\"23:59\"}]"));

      create(key(alice), body.toString()).andExpect(status().isCreated());

      assertThat(stored(id(alice)).getAvailableTimes().get(0).getEndTime())
          .isEqualTo(LocalTime.of(23, 59));
    }

    /**
     * PS9c: a value that is not a time at all -> 400 from Spring when the JSON is read (not a rule
     * of PreferenceService, which does not limit slots), nothing stored.
     */
    @ParameterizedTest(name = "endTime {0}")
    @ValueSource(strings = {"24:00", "25:00", "12:60", "-01:00", "2:00 PM", "noon"})
    void invalidClockTimeReturnsBadRequest(String time) throws Exception {
      ObjectNode body = preference(id(alice));
      body.set(
          "availableTimes",
          JSON.readTree(
              "[{\"day\":\"MONDAY\",\"startTime\":\"14:00\",\"endTime\":\"" + time + "\"}]"));

      create(key(alice), body.toString()).andExpect(status().isBadRequest());

      assertNoPreference(id(alice));
    }

    /** PS5c: course of 256 characters (B, above the column size) -> 400, nothing stored. */
    @Test
    void courseJustAboveMaximumLengthReturnsBadRequest() throws Exception {
      ObjectNode body = preference(id(alice)).put("course", "c".repeat(256));

      create(key(alice), body.toString()).andExpect(status().isBadRequest());

      assertNoPreference(id(alice));
    }

    /** PS7b: preferredGroupSize left out of the body -> 400, nothing stored. */
    @Test
    void missingGroupSizeReturnsBadRequest() throws Exception {
      ObjectNode body = preference(id(alice));
      body.remove("preferredGroupSize");

      create(key(alice), body.toString()).andExpect(status().isBadRequest());

      assertNoPreference(id(alice));
    }

    /** PA3: no id in the body -> 400. */
    @Test
    void missingIdReturnsBadRequest() throws Exception {
      ObjectNode body = preference(id(alice));
      body.remove("id");

      create(key(alice), body.toString()).andExpect(status().isBadRequest());

      assertPreferencesAdded(0);
    }

    /** PA1: key not issued to any student, or empty (B) -> 401, nothing stored. */
    @ParameterizedTest(name = "key \"{0}\"")
    @ValueSource(strings = {"not-a-real-key", ""})
    void unknownKeyReturnsUnauthorized(String key) throws Exception {
      create(key, preference(id(alice)).toString()).andExpect(status().isUnauthorized());

      assertNoPreference(id(alice));
    }

    /** PA5: student id -1, 0 (B), newest + 1 (B) and Long.MAX_VALUE (B) -> 404. */
    @Test
    void unknownStudentReturnsNotFound() throws Exception {
      for (long studentId : new long[] {-1L, 0L, id(bob) + 1, Long.MAX_VALUE}) {
        create(key(alice), preference(studentId).toString()).andExpect(status().isNotFound());
      }

      assertPreferencesAdded(0);
    }

    /** PA13: no X-API-KEY header -> 400 from Spring before the handler runs. */
    @Test
    void missingKeyHeaderReturnsBadRequest() throws Exception {
      mockMvc
          .perform(
              post("/api/")
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(preference(id(alice)).toString()))
          .andExpect(status().isBadRequest());

      assertNoPreference(id(alice));
    }

    /** PA14: malformed JSON, a JSON array, or a value of the wrong type -> 400 from Spring. */
    @ParameterizedTest(name = "body: {0}")
    @ValueSource(
        strings = {
          "{",
          "[]",
          "{\"id\":\"abc\"}",
          "{\"id\":1,\"preferredGroupSize\":\"three\"}",
          "{\"id\":1,\"availableTimes\":[{\"day\":\"FUNDAY\"}]}"
        })
    void unreadableBodyReturnsBadRequest(String body) throws Exception {
      create(key(alice), body).andExpect(status().isBadRequest());

      assertPreferencesAdded(0);
    }

    /** PA16: body sent as text/plain -> 415. */
    @Test
    void nonJsonContentTypeReturnsUnsupportedMediaType() throws Exception {
      mockMvc
          .perform(
              post("/api/")
                  .header("X-API-KEY", key(alice))
                  .contentType(MediaType.TEXT_PLAIN)
                  .content(preference(id(alice)).toString()))
          .andExpect(status().isUnsupportedMediaType());

      assertNoPreference(id(alice));
    }
  }

  /** PUT /api/{id}. */
  @Nested
  class Update {

    /** PA7 / PS11: valid new values -> 200; a second request reads the new values. */
    @Test
    void validUpdateIsStoredAndReadBack() throws Exception {
      create(key(alice), preference(id(alice)).toString()).andExpect(status().isCreated());
      ObjectNode changed = preference(id(alice)).put("meetingMode", "HYBRID");
      changed.put("preferredGroupSize", 5);

      update(key(alice), id(alice), changed.toString()).andExpect(status().isOk());

      read(key(alice), id(alice))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.meetingMode").value("HYBRID"))
          .andExpect(jsonPath("$.preferredGroupSize").value(5));
      assertThat(stored(id(alice)).getPreferredGroupSize()).isEqualTo(5);
    }

    /** PA8 / PS14: size 6 (B, the maximum) on update -> 400; the stored preference is unchanged. */
    @Test
    void invalidUpdateReturnsBadRequestAndKeepsStoredValues() throws Exception {
      create(key(alice), preference(id(alice)).toString()).andExpect(status().isCreated());
      ObjectNode changed = preference(id(alice)).put("course", "MATH2000-IT");
      changed.put("preferredGroupSize", 6);

      update(key(alice), id(alice), changed.toString()).andExpect(status().isBadRequest());

      Preference stored = stored(id(alice));
      assertThat(stored.getCourse()).isEqualTo("COMS4156-IT");
      assertThat(stored.getPreferredGroupSize()).isEqualTo(3);
    }

    /** PA9: no preference saved yet, or no such student -> 404. */
    @Test
    void missingPreferenceOrStudentReturnsNotFound() throws Exception {
      update(key(alice), id(alice), preference(id(alice)).toString())
          .andExpect(status().isNotFound());
      update(key(alice), Long.MAX_VALUE, preference(id(alice)).toString())
          .andExpect(status().isNotFound());

      assertPreferencesAdded(0);
    }

    /** PA6: unknown key -> 401. */
    @Test
    void unknownKeyReturnsUnauthorized() throws Exception {
      update("not-a-real-key", id(alice), preference(id(alice)).toString())
          .andExpect(status().isUnauthorized());
    }

    /** PA15: non-numeric id in the path -> 400 from Spring. */
    @Test
    void nonNumericIdReturnsBadRequest() throws Exception {
      mockMvc
          .perform(
              put("/api/abc")
                  .header("X-API-KEY", key(alice))
                  .contentType(MediaType.APPLICATION_JSON)
                  .content(preference(id(alice)).toString()))
          .andExpect(status().isBadRequest());
    }
  }

  /** GET /api/{id}. */
  @Nested
  class Read {

    /** PA12: student has no preference -> 404. */
    @Test
    void noPreferenceReturnsNotFound() throws Exception {
      read(key(alice), id(alice)).andExpect(status().isNotFound());
    }

    /** PA10: unknown key -> 401. */
    @Test
    void unknownKeyReturnsUnauthorized() throws Exception {
      read("not-a-real-key", id(alice)).andExpect(status().isUnauthorized());
    }

    /** PA13: no X-API-KEY header -> 400 from Spring. */
    @Test
    void missingKeyHeaderReturnsBadRequest() throws Exception {
      mockMvc.perform(get("/api/" + id(alice))).andExpect(status().isBadRequest());
    }
  }

  /**
   * Two clients (two students, two API keys). There is no owner check yet (it needs a change in
   * ApiController, see the README), so these tests cover separate data per client and one client
   * seeing data the other created (Bob's group in Alice's find results).
   */
  @Nested
  class MultipleClients {

    /** PA2, PA11: each client stores its own preference and reads back only its own values. */
    @Test
    void eachClientKeepsItsOwnPreference() throws Exception {
      create(key(alice), preference(id(alice)).toString()).andExpect(status().isCreated());
      ObjectNode bobs = preference(id(bob)).put("course", "MATH2000-IT");
      create(key(bob), bobs.toString()).andExpect(status().isCreated());

      read(key(alice), id(alice)).andExpect(jsonPath("$.course").value("COMS4156-IT"));
      read(key(bob), id(bob)).andExpect(jsonPath("$.course").value("MATH2000-IT"));
      assertPreferencesAdded(2);
    }

    /**
     * Integration with matching: Alice's stored preference is what GET /api/find uses, so the
     * group Bob creates with the same course, mode, style and time is recommended to her.
     */
    @Test
    void storedPreferenceIsUsedByFind() throws Exception {
      long groupId = createGroup(bob, "ONLINE");
      create(key(alice), preference(id(alice)).toString()).andExpect(status().isCreated());
      entityManager.flush();
      entityManager.clear();

      mockMvc
          .perform(
              get("/api/find")
                  .header("X-API-KEY", key(alice))
                  .param("studentId", String.valueOf(id(alice))))
          .andExpect(status().isOk())
          .andExpect(jsonPath("$.length()").value(1))
          .andExpect(jsonPath("$[0].groupId").value(groupId));
    }
  }

  /** A valid preference body: COMS4156-IT, ONLINE, size 3, Collaborative, Monday 14:00-16:00. */
  private static ObjectNode preference(long studentId) {
    return (ObjectNode)
        JSON.readTree(
            """
            {"id":%d,"course":"COMS4156-IT","meetingMode":"ONLINE","preferredGroupSize":3,
             "studyStyles":["Collaborative"],
             "availableTimes":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
            """
                .formatted(studentId));
  }

  /** Applies "field=json" to the body, e.g. "preferredGroupSize=1". */
  private static ObjectNode withChange(ObjectNode body, String change) {
    int split = change.indexOf('=');
    body.set(change.substring(0, split), JSON.readTree(change.substring(split + 1)));
    return body;
  }

  /** Reads the preference from the database (not the persistence context). */
  private Preference stored(long studentId) {
    entityManager.flush();
    entityManager.clear();
    return preferenceRepository.findById(studentId).orElseThrow();
  }

  private void assertPreferencesAdded(long added) {
    entityManager.flush();
    assertThat(preferenceRepository.count()).isEqualTo(preferencesBefore + added);
  }

  private void assertNoPreference(long studentId) {
    entityManager.flush();
    entityManager.clear();
    assertThat(preferenceRepository.findById(studentId)).isEmpty();
  }

  private ResultActions create(String apiKey, String body) throws Exception {
    return mockMvc.perform(
        post("/api/")
            .header("X-API-KEY", apiKey)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions update(String apiKey, long studentId, String body) throws Exception {
    return mockMvc.perform(
        put("/api/" + studentId)
            .header("X-API-KEY", apiKey)
            .contentType(MediaType.APPLICATION_JSON)
            .content(body));
  }

  private ResultActions read(String apiKey, long studentId) throws Exception {
    return mockMvc.perform(get("/api/" + studentId).header("X-API-KEY", apiKey));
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

  private long createGroup(JsonNode creator, String meetingMode) throws Exception {
    String request =
        """
        {"creatorStudentId":%d,"name":"Preference IT group","course":"COMS4156-IT",
         "maxMembers":3,"meetingMode":"%s","studyStyles":["Collaborative"],
         "schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
        """
            .formatted(id(creator), meetingMode);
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

  private static long id(JsonNode student) {
    return student.get("id").asLong();
  }

  private static String key(JsonNode student) {
    return student.get("apiKey").asString();
  }
}
