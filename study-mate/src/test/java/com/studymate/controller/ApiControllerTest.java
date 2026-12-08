package com.studymate.controller;

// AI-generated (Claude Code): this entire test class was written by AI and
// reviewed/accepted by Hyunwoo Kang. See README "AI Documentation" section.

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.studymate.domain.Preference;
import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.dto.JoinGroupRequest;
import com.studymate.dto.RegisterStudentRequest;
import com.studymate.dto.RegisterStudentResponse;
import com.studymate.service.MatchingService;
import com.studymate.service.PreferenceService;
import com.studymate.service.StudentService;
import com.studymate.service.StudyGroupService;
import com.studymate.service.StudyMateApiService;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

/** Unit tests for the find and join endpoints in {@link ApiController}. */
@ExtendWith(MockitoExtension.class)
public class ApiControllerTest {

  @Mock private StudyMateApiService studyMateApiService;
  @Mock private StudentService studentService;
  @Mock private MatchingService matchingService;
  @Mock private StudyGroupService studyGroupService;

  @Mock private PreferenceService preferenceService;

  @InjectMocks private ApiController apiController;

  private static final String VALID_KEY = "valid-key1";
  private static final String INVALID_KEY = "invalid-key";
  private static final String OTHER_KEY = "valid-key-of-another-student";
  private static final Long STUDENT_ID = 1L;
  private static final Long GROUP_ID = 1L;

  private Student student;
  private Preference preference;
  private StudyGroup studyGroup;
  private JoinGroupRequest joinGroupRequest;

  @BeforeEach
  void setUp() {
    // student
    student = new Student();
    student.setId(STUDENT_ID);
    student.setStudentId("hk3382");
    student.setName("Harry");
    student.setEmail("harry@example.com");
    student.setSchool("Columbia");
    student.setMajor("Computer Science");
    student.setYear(4);
    student.setApiKey(VALID_KEY);

    // preference
    preference = new Preference();
    preference.setCourse("COMS4156");
    preference.setMeetingMode("in-person");
    preference.setPreferredGroupSize(4);
    preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
    preference.setAvailableTimes(new ArrayList<>());

    // study group
    studyGroup = new StudyGroup();
    studyGroup.setGroupId(GROUP_ID);
    studyGroup.setName("COMS 4156 Study Group");
    studyGroup.setSchool("Columbia");
    studyGroup.setCourse("COMS4156");
    studyGroup.setMemberIds(new ArrayList<>(List.of("other-student")));
    studyGroup.setMaxMembers(4);
    studyGroup.setNumMembers(1);
    studyGroup.setSchedules(new ArrayList<>());
    studyGroup.setStudyStyles(new ArrayList<>(List.of("focused")));
    studyGroup.setMeetingMode("in-person");
    studyGroup.setRecruiting(true);

    // join request body
    joinGroupRequest = new JoinGroupRequest();
    joinGroupRequest.setStudentId(STUDENT_ID);
    joinGroupRequest.setGroupId(GROUP_ID);
  }

  // ---------- GET /api/find : findCompatibleStudyGroups ----------
  // Partitions F1-F5 (see partition doc). F6 (missing header) and F7 (non-numeric studentId)
  // are rejected by Spring before the handler runs, so they are covered by MockMvc integration
  // tests. Result-count boundaries (0 / 1-3 / >3) are covered by MatchingServiceTest.

  /** F1: invalid API key -> 401. */
  @Test
  void findCompatibleStudyGroupsWithInvalidApiKeyReturnsUnauthorized() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(INVALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
  }

  /** F2: student does not exist -> 404. */
  @Test
  void findCompatibleStudyGroupsWithNonExistentStudentReturnsNotFound() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(null);

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  /** F3: student has no preference -> 400. */
  @Test
  void findCompatibleStudyGroupsWithoutPreferenceReturnsBadRequest() throws Exception {
    // Arrange
    student.setPreference(null);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }

  /** F5: at least one match -> 200 with the ranked list. */
  @Test
  void findCompatibleStudyGroupsSuccessReturnsRankedMatches() throws Exception {
    // Arrange
    student.setPreference(preference);
    List<StudyGroup> matches = List.of(studyGroup);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(matchingService.findCompatibleStudyGroups(student)).thenReturn(matches);

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(matches);
  }

  /** F4: no compatible group -> 200 with an empty list. */
  @Test
  void findCompatibleStudyGroupsWithNoCompatibleGroupsReturnsEmptyList() throws Exception {
    // Arrange
    student.setPreference(preference);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(matchingService.findCompatibleStudyGroups(student)).thenReturn(Collections.emptyList());

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat((List<?>) response.getBody()).isEmpty();
  }

  /** F8: valid key of a different student -> 403, no matching runs. AI-generated (Claude Code). */
  @Test
  void findCompatibleStudyGroupsWithAnotherStudentsKeyReturnsForbidden() {
    // Arrange: OTHER_KEY is a registered key, but student 1 owns VALID_KEY
    student.setPreference(preference);
    when(studyMateApiService.validateApiKey(OTHER_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);

    // Act
    ResponseEntity<?> response = apiController.findCompatibleStudyGroups(OTHER_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    verify(matchingService, never()).findCompatibleStudyGroups(any());
  }

  // ---------- POST /api/join : joinStudyGroup ----------
  // Partitions J1-J9 (see partition doc). canJoin == false covers both "full" and
  // "not recruiting"; their boundaries are tested in StudyGroupServiceTest.

  /** J1: invalid API key -> 401, nothing joined. */
  @Test
  void joinStudyGroupWithInvalidApiKeyReturnsUnauthorized() {
    // Arrange
    when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(INVALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    verify(studyGroupService, never()).joinGroupAtomically(student, GROUP_ID);
  }

  /** J2: student does not exist -> 400, nothing joined. */
  @Test
  void joinStudyGroupWithNonExistentStudentReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(null);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studyGroupService, never()).joinGroupAtomically(student, GROUP_ID);
  }

  /** J3: group does not exist -> 400, nothing joined. */
  @Test
  void joinStudyGroupWithNonExistentGroupReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(null);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studyGroupService, never()).joinGroupAtomically(student, GROUP_ID);
  }

  /** J4: already a member -> 200 with the current group (idempotent), nothing joined. */
  @Test
  void joinStudyGroupWhenAlreadyMemberIsIdempotentAndReturnsOk() {
    // Arrange: duplicate join request for a student who is already in the group
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
    when(studyGroupService.isMember(student, studyGroup)).thenReturn(true);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert: success with the current group record, no duplicate membership added
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(studyGroup);
    verify(studyGroupService, never()).joinGroupAtomically(student, GROUP_ID);
  }

  /** J5: group cannot be joined (full or not recruiting) -> 400, nothing joined. */
  @Test
  void joinStudyGroupWhenGroupFullReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
    when(studyGroupService.isMember(student, studyGroup)).thenReturn(false);
    when(studyGroupService.canJoin(studyGroup)).thenReturn(false);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studyGroupService, never()).joinGroupAtomically(student, GROUP_ID);
  }

  /** J6: valid join -> 200 and the student is added. */
  @Test
  void joinStudyGroupSuccessAddsMemberAndReturnsOk() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
    when(studyGroupService.isMember(student, studyGroup)).thenReturn(false);
    when(studyGroupService.canJoin(studyGroup)).thenReturn(true);
    when(studyGroupService.joinGroupAtomically(student, GROUP_ID)).thenReturn(studyGroup);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(studyGroup);
    verify(studyGroupService).joinGroupAtomically(student, GROUP_ID);
  }

  /** J8a: missing body -> 400 before any database lookup. */
  @Test
  void joinStudyGroupWithMissingBodyReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, null);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studentService, never()).findStudentById(any());
  }

  /** J8b: missing studentId -> 400 before any database lookup. */
  @Test
  void joinStudyGroupWithMissingStudentIdReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    joinGroupRequest.setStudentId(null);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studentService, never()).findStudentById(any());
  }

  /** J8c: missing groupId -> 400 before any database lookup. */
  @Test
  void joinStudyGroupWithMissingGroupIdReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    joinGroupRequest.setGroupId(null);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    verify(studyGroupService, never()).findStudyGroupById(any());
  }

  /**
   * J7: valid key of a different student -> 403, nothing joined. One client cannot add another
   * client's student to a group. AI-generated (Claude Code).
   */
  @Test
  void joinStudyGroupWithAnotherStudentsKeyReturnsForbidden() {
    // Arrange
    when(studyMateApiService.validateApiKey(OTHER_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(OTHER_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    verify(studyGroupService, never()).joinGroupAtomically(any(), any());
  }

  /**
   * J9: the group had a seat when checked, but another client took it first, so the atomic join
   * returns null -> 400. AI-generated (Claude Code).
   */
  @Test
  void joinStudyGroupWhenLastSeatTakenConcurrentlyReturnsBadRequest() {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(studentService.findStudentById(STUDENT_ID)).thenReturn(student);
    when(studyGroupService.findStudyGroupById(GROUP_ID)).thenReturn(studyGroup);
    when(studyGroupService.isMember(student, studyGroup)).thenReturn(false);
    when(studyGroupService.canJoin(studyGroup)).thenReturn(true);
    when(studyGroupService.joinGroupAtomically(student, GROUP_ID)).thenReturn(null);

    // Act
    ResponseEntity<?> response = apiController.joinStudyGroup(VALID_KEY, joinGroupRequest);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }

  // Preference API Testing

  // ---------- POST /api/ : addStudentStudyPreferences ----------

  @Test
  void addStudentStudyPreferencesWithInvalidApiKeyReturnsUnauthorized() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

    // Act
    ResponseEntity<Preference> response =
        apiController.addStudentStudyPreferences(INVALID_KEY, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    verify(preferenceService, never()).addStudentStudyPreferences(any());
  }

  @Test
  void addStudentStudyPreferencesSuccessReturnsCreated() throws Exception {
    // Arrange
    preference.setId(STUDENT_ID);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.addStudentStudyPreferences(preference)).thenReturn(preference);

    // Act
    ResponseEntity<Preference> response =
        apiController.addStudentStudyPreferences(VALID_KEY, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(response.getBody()).isEqualTo(preference);
    verify(preferenceService).addStudentStudyPreferences(preference);
  }

  @Test
  void addStudentStudyPreferencesWithNonExistentStudentReturnsNotFound() throws Exception {
    // Arrange
    preference.setId(STUDENT_ID);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.addStudentStudyPreferences(preference))
        .thenThrow(new NoSuchElementException("Student not found for studentId " + STUDENT_ID));

    // Act
    ResponseEntity<Preference> response =
        apiController.addStudentStudyPreferences(VALID_KEY, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  @Test
  void addStudentStudyPreferencesWithoutIdReturnsBadRequest() throws Exception {
    // Arrange
    preference.setId(null);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.addStudentStudyPreferences(preference))
        .thenThrow(new IllegalArgumentException("id is required"));

    // Act
    ResponseEntity<Preference> response =
        apiController.addStudentStudyPreferences(VALID_KEY, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
  }

  // ---------- PUT /api/{id} : updateStudentStudyPreferences ----------

  @Test
  void updateStudentStudyPreferencesWithInvalidApiKeyReturnsUnauthorized() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

    // Act
    ResponseEntity<Preference> response =
        apiController.updateStudentStudyPreferences(INVALID_KEY, STUDENT_ID, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    verify(preferenceService, never()).updateStudentStudyPreferences(anyLong(), any());
  }

  @Test
  void updateStudentStudyPreferencesSuccessReturnsOk() throws Exception {
    // Arrange
    Preference updated = new Preference();
    updated.setId(STUDENT_ID);
    updated.setCourse("COMS4111");
    updated.setMeetingMode("online");
    updated.setPreferredGroupSize(3);
    updated.setStudyStyles(new ArrayList<>(List.of("quiet")));
    updated.setAvailableTimes(new ArrayList<>());
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.updateStudentStudyPreferences(STUDENT_ID, preference))
        .thenReturn(updated);

    // Act
    ResponseEntity<Preference> response =
        apiController.updateStudentStudyPreferences(VALID_KEY, STUDENT_ID, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(updated);
    verify(preferenceService).updateStudentStudyPreferences(STUDENT_ID, preference);
  }

  @Test
  void updateStudentStudyPreferencesWithNonExistentPreferenceReturnsNotFound() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.updateStudentStudyPreferences(STUDENT_ID, preference))
        .thenThrow(new NoSuchElementException("Preference not found for studentId " + STUDENT_ID));

    // Act
    ResponseEntity<Preference> response =
        apiController.updateStudentStudyPreferences(VALID_KEY, STUDENT_ID, preference);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  // ---------- GET /api/{id} : getStudentStudyPreferences ----------

  @Test
  void getStudentStudyPreferencesWithInvalidApiKeyReturnsUnauthorized() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

    // Act
    ResponseEntity<Preference> response =
        apiController.getStudentStudyPreferences(INVALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    verify(preferenceService, never()).getStudentStudyPreferences(anyLong());
  }

  @Test
  void getStudentStudyPreferencesSuccessReturnsOk() throws Exception {
    // Arrange
    preference.setId(STUDENT_ID);
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.getStudentStudyPreferences(STUDENT_ID)).thenReturn(preference);

    // Act
    ResponseEntity<Preference> response =
        apiController.getStudentStudyPreferences(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
    assertThat(response.getBody()).isEqualTo(preference);
    verify(preferenceService).getStudentStudyPreferences(STUDENT_ID);
  }

  @Test
  void getStudentStudyPreferencesWithNonExistentPreferenceReturnsNotFound() throws Exception {
    // Arrange
    when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
    when(preferenceService.getStudentStudyPreferences(STUDENT_ID))
        .thenThrow(new NoSuchElementException("Preference not found for studentId " + STUDENT_ID));

    // Act
    ResponseEntity<Preference> response =
        apiController.getStudentStudyPreferences(VALID_KEY, STUDENT_ID);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
  }

  // ---------- POST /api/students : registerStudent ----------

  // AI-assisted (OpenAI Codex), reviewed by Kevin Chuang: original registration tests.
  // AI-modified (OpenAI Codex), reviewed by Kevin Chuang: request, response, and error mapping.
  // Partitions: RS-14.
  @Test
  void registerStudentSuccessReturnsCreated() {
    // Arrange
    RegisterStudentRequest request = new RegisterStudentRequest();
    request.setStudentId("hc3689");
    request.setName("Kevin");
    request.setEmail("kevin@example.com");
    request.setSchool("Columbia");
    request.setMajor("Computer Science");
    request.setYear(1);

    when(studentService.registerStudent(any(Student.class))).thenReturn(student);

    // Act
    ResponseEntity<?> response = apiController.registerStudent(request);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
    assertThat(response.getBody()).isInstanceOf(RegisterStudentResponse.class);

    RegisterStudentResponse body = (RegisterStudentResponse) response.getBody();

    assertThat(body.getId()).isEqualTo(student.getId());
    assertThat(body.getStudentId()).isEqualTo(student.getStudentId());
    assertThat(body.getName()).isEqualTo(student.getName());
    assertThat(body.getApiKey()).isEqualTo(student.getApiKey());
    assertThat(body.getEmail()).isEqualTo(student.getEmail());
    assertThat(body.getSchool()).isEqualTo(student.getSchool());
    assertThat(body.getMajor()).isEqualTo(student.getMajor());
    assertThat(body.getYear()).isEqualTo(student.getYear());

    ArgumentCaptor<Student> captured = ArgumentCaptor.forClass(Student.class);
    verify(studentService).registerStudent(captured.capture());
    Student submitted = captured.getValue();
    assertThat(submitted.getStudentId()).isEqualTo(request.getStudentId());
    assertThat(submitted.getName()).isEqualTo(request.getName());
    assertThat(submitted.getEmail()).isEqualTo(request.getEmail());
    assertThat(submitted.getSchool()).isEqualTo(request.getSchool());
    assertThat(submitted.getMajor()).isEqualTo(request.getMajor());
    assertThat(submitted.getYear()).isEqualTo(request.getYear());
    assertThat(submitted.getId()).isNull();
    assertThat(submitted.getApiKey()).isNull();
  }

  // Partitions: RS-14.
  @Test
  void registerStudentWithInvalidInformationReturnsBadRequest() {
    // Arrange
    RegisterStudentRequest request = new RegisterStudentRequest();
    request.setStudentId("hc3689");

    when(studentService.registerStudent(any(Student.class)))
        .thenThrow(new IllegalArgumentException("Invalid student information"));

    // Act
    ResponseEntity<?> response = apiController.registerStudent(request);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(response.getBody()).isEqualTo("Invalid student information");
  }

  // Partitions: RS-14.
  @Test
  void registerStudentWithDuplicateIdReturnsConflict() {
    // Arrange
    RegisterStudentRequest request = new RegisterStudentRequest();
    request.setStudentId("hc3689");

    when(studentService.registerStudent(any(Student.class)))
        .thenThrow(new IllegalStateException("Student ID already registered"));

    // Act
    ResponseEntity<?> response = apiController.registerStudent(request);

    // Assert
    assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
    assertThat(response.getBody()).isEqualTo("Student ID already registered");
  }
}
