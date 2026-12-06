package com.studymate.controller;

// AI-generated (Claude Code): this test class was written by AI and
// reviewed/accepted by Ziyue Fang. See README "AI Documentation" section.

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.dto.LeaveGroupRequest;
import com.studymate.service.MatchingService;
import com.studymate.service.PreferenceService;
import com.studymate.service.StudentService;
import com.studymate.service.StudyGroupService;
import com.studymate.service.StudyMateApiService;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/**
 * Controller-level API tests for POST /api/leave. All collaborators are mocked, so these tests only
 * check the endpoint's decision logic and status codes. Partition IDs (L*) match the table in
 * README section 6, "Leave Study Group testing"; the same scenarios run with real classes in {@code
 * LeaveGroupIntegrationTest}.
 */
@ExtendWith(MockitoExtension.class)
public class LeaveStudyGroupControllerTest {

  @Mock private PreferenceService preferenceService;
  @Mock private StudyMateApiService studyMateApiService;
  @Mock private StudentService studentService;
  @Mock private MatchingService matchingService;
  @Mock private StudyGroupService studyGroupService;

  @InjectMocks private ApiController apiController;

  private static final String VALID_KEY = "valid-key1";
  private static final String OTHER_STUDENT_KEY = "valid-key2";
  private static final String INVALID_KEY = "invalid-key";
  private static final Long STUDENT_ID = 1L;
  private static final Long GROUP_ID = 1L;

  private Student student;
  private StudyGroup studyGroup;
  private LeaveGroupRequest leaveGroupRequest;

  @BeforeEach
  void setUp() {
    // student who owns VALID_KEY
    student = new Student();
    student.setId(STUDENT_ID);
    student.setStudentId("zf2389");
    student.setName("Ziyue");
    student.setEmail("ziyue@example.com");
    student.setSchool("Columbia");
    student.setMajor("Computer Science");
    student.setYear(3);
    student.setApiKey(VALID_KEY);

    // group that currently contains the student
    studyGroup = new StudyGroup();
    studyGroup.setGroupId(GROUP_ID);
    studyGroup.setName("COMS 4156 Study Group");
    studyGroup.setSchool("Columbia");
    studyGroup.setCourse("COMS4156");
    studyGroup.setMemberIds(new ArrayList<>(List.of("other-student", "zf2389")));
    studyGroup.setMaxMembers(4);
    studyGroup.setNumMembers(2);
    studyGroup.setSchedules(new ArrayList<>());
    studyGroup.setStudyStyles(new ArrayList<>(List.of("focused")));
    studyGroup.setMeetingMode("in-person");
    studyGroup.setRecruiting(true);

    leaveGroupRequest = request(STUDENT_ID, GROUP_ID);
  }

  private static LeaveGroupRequest request(Long studentId, Long groupId) {
    LeaveGroupRequest request = new LeaveGroupRequest();
    request.setStudentId(studentId);
    request.setGroupId(groupId);
    return request;
  }

  /** Requests rejected before any student or group lookup. */
  @Nested
  class RejectedBeforeLookup {

    /** L1: X-API-KEY does not belong to any student -> 401, nothing looked up. */
    @Test
    void invalidApiKeyReturnsUnauthorized() {
      when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

      ResponseEntity<?> response = apiController.leaveStudyGroup(INVALID_KEY, leaveGroupRequest);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
      verifyNoInteractions(studentService, studyGroupService);
    }

    /** L1: the key is checked before the body, so a bad key with no body is still 401. */
    @Test
    void invalidApiKeyWinsOverMissingBody() {
      when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

      ResponseEntity<?> response = apiController.leaveStudyGroup(INVALID_KEY, null);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    /** L3a: no request body -> 400. */
    @Test
    void nullBodyReturnsBadRequest() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);

      ResponseEntity<?> response = apiController.leaveStudyGroup(VALID_KEY, null);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
      verifyNoInteractions(studentService, studyGroupService);
    }

    /** L3b: body without studentId -> 400 before any database lookup. */
    @Test
    void missingStudentIdReturnsBadRequest() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);

      ResponseEntity<?> response =
          apiController.leaveStudyGroup(VALID_KEY, request(null, GROUP_ID));

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
      verifyNoInteractions(studentService, studyGroupService);
    }

    /** L3c: body without groupId -> 400 before any database lookup. */
    @Test
    void missingGroupIdReturnsBadRequest() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);

      ResponseEntity<?> response =
          apiController.leaveStudyGroup(VALID_KEY, request(STUDENT_ID, null));

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
      verifyNoInteractions(studentService, studyGroupService);
    }

    /** L3d: empty body {} (both ids missing) -> 400. */
    @Test
    void bothIdsMissingReturnsBadRequest() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);

      ResponseEntity<?> response = apiController.leaveStudyGroup(VALID_KEY, request(null, null));

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
      verifyNoInteractions(studentService, studyGroupService);
    }
  }

  /** Requests whose ids do not resolve, or whose key belongs to someone else. */
  @Nested
  class LookupAndOwnership {

    /**
     * L4: unknown student -> 404. Boundary ids: -1 and 0 (below the first generated id, B) and
     * Long.MAX_VALUE (B); none of them exists.
     */
    @ParameterizedTest(name = "studentId {0}")
    @ValueSource(longs = {-1L, 0L, 2L, Long.MAX_VALUE})
    void unknownStudentReturnsNotFound(long unknownStudentId) {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(studentService.findStudentById(unknownStudentId)).thenReturn(null);
      when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);

      ResponseEntity<?> response =
          apiController.leaveStudyGroup(VALID_KEY, request(unknownStudentId, GROUP_ID));

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
      verify(studyGroupService, never()).leaveGroup(any(), any());
    }

    /** L5: unknown group -> 404. Boundary ids as in L4. */
    @ParameterizedTest(name = "groupId {0}")
    @ValueSource(longs = {-1L, 0L, 2L, Long.MAX_VALUE})
    void unknownGroupReturnsNotFound(long unknownGroupId) {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
      when(studyGroupService.findStudyGroupById(unknownGroupId)).thenReturn(null);

      ResponseEntity<?> response =
          apiController.leaveStudyGroup(VALID_KEY, request(STUDENT_ID, unknownGroupId));

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
      verify(studyGroupService, never()).leaveGroup(any(), any());
    }

    /** L6: a real key that belongs to a different student -> 403, nothing removed. */
    @Test
    void anotherStudentsKeyReturnsForbidden() {
      when(studyMateApiService.validateApiKey(OTHER_STUDENT_KEY)).thenReturn(true);
      when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
      when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);

      ResponseEntity<?> response =
          apiController.leaveStudyGroup(OTHER_STUDENT_KEY, leaveGroupRequest);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
      verify(studyGroupService, never()).isMember(any(), any());
      verify(studyGroupService, never()).leaveGroup(any(), any());
    }
  }

  /** Requests that pass every check. */
  @Nested
  class Accepted {

    /** L7: the student is not (or no longer) a member -> 200 with the group unchanged. */
    @Test
    void notMemberIsIdempotentAndReturnsOk() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
      when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
      when(studyGroupService.isMember(student, studyGroup)).thenReturn(false);

      ResponseEntity<?> response = apiController.leaveStudyGroup(VALID_KEY, leaveGroupRequest);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(response.getBody()).isEqualTo(studyGroup);
      verify(studyGroupService, never()).leaveGroup(any(), any());
    }

    /** L8: a member leaves -> 200 with the saved group returned by the service. */
    @Test
    void memberLeavesAndReturnsOk() {
      StudyGroup updated = new StudyGroup();
      updated.setGroupId(GROUP_ID);
      updated.setMemberIds(new ArrayList<>(List.of("other-student")));
      updated.setNumMembers(1);

      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
      when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
      when(studyGroupService.isMember(student, studyGroup)).thenReturn(true);
      when(studyGroupService.leaveGroup(student, studyGroup)).thenReturn(updated);

      ResponseEntity<?> response = apiController.leaveStudyGroup(VALID_KEY, leaveGroupRequest);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(response.getBody()).isEqualTo(updated);
      verify(studyGroupService).leaveGroup(student, studyGroup);
    }
  }
}
