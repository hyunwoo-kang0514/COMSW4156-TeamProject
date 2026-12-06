package com.studymate;
import static org.hamcrest.Matchers.hasItem;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Internal integration tests for GET /api/find (findCompatibleStudyGroups) and POST /api/join (join)
 *
 * <p>What is integrated: ApiController, StudentService, PreferenceService, StudyGroupService, StudyMateApiService, JoinGroupRequest
 * MatchingService and the JPA repositories run together with no test doubles, against the H2
 * in-memory database from src/test/resources/application.properties. Every prerequisite (students,
 * preferences, groups) is created through the real HTTP endpoints, so these tests reuse the
 * scenarios of ApiControllerTest (F*, J*) with the mocks replaced by the real classes.
 *
 * <p>Isolation: all tests share one Spring context and database, so each test uses its own course
 * code and student ids.
 *
 */
@SpringBootTest
@AutoConfigureMockMvc
public class FindJoinIntegrationTest {

    private static final AtomicInteger COUNTER = new AtomicInteger();

    @Autowired private MockMvc mockMvc;


    /** Registers a student through POST /api/students.
     *  AI-generated (Claude), reviewed by Hyunwoo Kang. See README "AI Documentation".
     */
    private TestStudent register() throws Exception {
        String studentId = "it-" + COUNTER.incrementAndGet();
        String body =
                """
                {"studentId":"%s","name":"Integration Student","email":"%s@example.test",
                 "school":"Columbia","major":"Computer Science","year":3}
                """
                        .formatted(studentId, studentId);
        String response =
                mockMvc
                        .perform(post("/api/students").contentType(MediaType.APPLICATION_JSON).content(body))
                        .andExpect(status().isCreated())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        long id = ((Number) JsonPath.read(response, "$.id")).longValue();
        String apiKey = JsonPath.read(response, "$.apiKey");
        return new TestStudent(id, studentId, apiKey);
    }

    /** Saves a preference through POST /api/ that matches groups made by {@link #createGroup}.
     *  AI-generated (Claude), reviewed by Hyunwoo Kang. See README "AI Documentation".
     */
    private void savePreference(TestStudent student, String course, int preferredSize)
            throws Exception {
        String body =
                """
                {"id":%d,"course":"%s","meetingMode":"ONLINE","preferredGroupSize":%d,
                 "studyStyles":["DISCUSSION"],
                 "availableTimes":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
                """
                        .formatted(student.id(), course, preferredSize);
        mockMvc
                .perform(
                        post("/api/")
                                .header("X-API-KEY", student.apiKey())
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(body))
                .andExpect(status().isCreated());
    }

    /** Creates a group through POST /api/groups; the creator becomes its first member.
     *  AI-generated (Claude), reviewed by Hyunwoo Kang. See README "AI Documentation".
     */
    private long createGroup(TestStudent creator, String course, int maxMembers) throws Exception {
        String body =
                """
                {"creatorStudentId":%d,"name":"Integration group","course":"%s","maxMembers":%d,
                 "meetingMode":"ONLINE","studyStyles":["DISCUSSION"],
                 "schedules":[{"day":"MONDAY","startTime":"14:00","endTime":"16:00"}]}
                """
                        .formatted(creator.id(), course, maxMembers);
        String response =
                mockMvc
                        .perform(
                                post("/api/groups")
                                        .header("X-API-KEY", creator.apiKey())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content(body))
                        .andExpect(status().isOk())
                        .andReturn()
                        .getResponse()
                        .getContentAsString();
        return ((Number) JsonPath.read(response, "$.groupId")).longValue();
    }

    private String joinBody(TestStudent student, long groupId) {
        return "{\"studentId\":" + student.id() + ",\"groupId\":" + groupId + "}";
    }

    /** A registered student: database id, school id and API key. */
    public record TestStudent(long id, String studentId, String apiKey) {
    }

    // ---------- GET /api/find ----------

    @Nested
    class Find {

        /** F1 (real classes): a group created over HTTP is returned by the real matcher. */
        @Test
        void findReturnsGroupCreatedThroughApi() throws Exception {
            TestStudent owner = register();
            TestStudent seeker = register();
            // Unique course so groups created by other tests never show up here
            String courseName = "IT-FIND-1";
            // create group -> owner
            long groupId = createGroup(owner, courseName, 3);
            // save preference of the seeker
            savePreference(seeker, courseName, 3);

            // Now seeker user "find" to find comparable group
            mockMvc
                    .perform(
                            get("/api/find")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .param("studentId", String.valueOf(seeker.id())))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].groupId").value(groupId));
        }

        /** F2 (real classes): a student tries use /api/find with invalid API key **/
        @Test
        void findReturnUnauthorized() throws Exception {
            TestStudent student = register();
            String apiKey = "Invalid-apikey";
            long studentId = student.id();

            mockMvc.perform(
                            get("/api/find")
                                    .header("X-API-KEY", apiKey)
                                    .param("studentId", String.valueOf(studentId)))
                    .andExpect(status().isUnauthorized());

        }


        /** F3 : check if registered student id in the DB not matches return NOT FOUND **/
        @Test
        void findReturnNotFound() throws Exception {
            TestStudent student = register();
            String apiKey = student.apiKey();
            String studentId = "9999999"; // Non-existing student ID
            mockMvc.perform(
                            get("/api/find")
                                    .header("X-API-KEY", apiKey)
                                    .param("studentId", studentId))
                    .andExpect(status().isNotFound());

        }

        /** F4 : check if student id not register preferences return BAD REQUEST  **/
        @Test
        void findReturnBadRequest() throws Exception {
            TestStudent student = register();
            String apiKey = student.apiKey();
            // Database id (numeric), so the 400 comes from the missing preference, not from parsing
            String studentId = String.valueOf(student.id());
            mockMvc.perform(
                            get("/api/find")
                                    .header("X-API-KEY", apiKey)
                                    .param("studentId", studentId))
                    .andExpect(status().isBadRequest());
        }

        /** F6: missing X-API-KEY header is rejected by Spring before the handler -> 400. */
        @Test
        void findWithoutApiKeyHeaderReturnsBadRequest() throws Exception {
            mockMvc.perform(get("/api/find").param("studentId", "1")).andExpect(status().isBadRequest());
        }

        /** F7: non-numeric studentId cannot be converted to Long -> 400. */
        @Test
        void findWithNonNumericStudentIdReturnsBadRequest() throws Exception {
            TestStudent caller = register();

            mockMvc
                    .perform(
                            get("/api/find")
                                    .header("X-API-KEY", caller.apiKey())
                                    .param("studentId", "invalid student id"))
                    .andExpect(status().isBadRequest());
        }


    }

    @Nested
    class Join {
        TestStudent groupOwner;
        TestStudent seeker;
        String courseName = "COMS4156";
        long groupId;
        String request;

        @BeforeEach
        void setUp() throws Exception {
            groupOwner = register();
            seeker = register();
            // create group -> owner
            groupId = createGroup(groupOwner, courseName, 3);
            // save preference of the seeker
            savePreference(seeker, courseName, 3);
            request = joinBody(seeker, groupId);
        }

        @Test
        void joinWithoutValidApiKey() throws Exception {
            request = joinBody(seeker, groupId);
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", "invalid-apikey")
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isUnauthorized());
        }

        @Test
        void joinWithoutRequest() throws Exception {
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey()))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void joinWithoutStudentId() throws Exception {
            String request = "{\"studentId\":" + null + ",\"groupId\":" + groupId + "}";
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void joinWithoutGroupId() throws Exception {
            String request = "{\"studentId\":" + seeker.id() + ",\"groupId\":" + null + "}";
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void joinWithNonExistStudentId() throws Exception {
            // Numeric id that is not in the database, so the JSON is valid and the lookup fails
            String request = "{\"studentId\":999999,\"groupId\":" + groupId + "}";
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void joinWithNonExistGroupId() throws Exception {
            // Real student, numeric group id that is not in the database
            String request = "{\"studentId\":" + seeker.id() + ",\"groupId\":999999}";
            mockMvc.perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isBadRequest());
        }

        @Test
        void joinGroupAndIsAlreadyMember() throws Exception {
            request = joinBody(seeker, groupId);

            // First join
            mockMvc
                    .perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.groupId").value(groupId))
                    .andExpect(jsonPath("$.numMembers").value(2))
                    .andExpect(jsonPath("$.memberIds", hasItem(seeker.studentId())));

            // Second Join
            mockMvc
                    .perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.numMembers").value(2))
                    .andExpect(jsonPath("$.memberIds.length()").value(2));

        }

        @Test
        void joinGroupNotAvailableGroupSize() throws Exception {
            groupId = createGroup(groupOwner, "test-course", 2);
            TestStudent seeker2 = register();
            String request = joinBody(seeker2, groupId);

            // Make the fulled group
            mockMvc
                    .perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.numMembers").value(2))
                    .andExpect(jsonPath("$.maxMembers").value(2))
                    .andExpect(jsonPath("$.memberIds.length()").value(2));

            request = joinBody(seeker, groupId);
            // Join that fulled group
            mockMvc
                    .perform(
                            post("/api/join")
                                    .header("X-API-KEY", seeker.apiKey())
                                    .contentType(MediaType.APPLICATION_JSON)
                                    .content(request))
                    .andExpect(status().isBadRequest());

        }




    }

}
