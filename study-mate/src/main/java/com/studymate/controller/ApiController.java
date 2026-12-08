package com.studymate.controller;

import com.studymate.domain.Preference;
import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.dto.JoinGroupRequest;
import com.studymate.dto.LeaveGroupRequest;
import com.studymate.dto.RegisterStudentRequest;
import com.studymate.dto.RegisterStudentResponse;
import com.studymate.request.CreateStudyGroupRequest;
import com.studymate.service.MatchingService;
import com.studymate.service.PreferenceService;
import com.studymate.service.StudentService;
import com.studymate.service.StudyGroupService;
import com.studymate.service.StudyMateApiService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import lombok.AllArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * REST entry points for StudyMate. The /find and /join handlers were debugged with AI assistance
 * (Claude Code): fixed an invalid double-@RequestBody binding on /join (moved to JoinGroupRequest +
 * POST), switched /find's studentId to @RequestParam, and corrected the already-a-member case on
 * /join to be idempotent (200 + current group) instead of a 400 error, per the proposal's
 * retry-safety requirement. See README "AI Documentation" section for details.
 */
@AllArgsConstructor
@RestController
@RequestMapping("/api")
public class ApiController {

  private final PreferenceService preferenceService;
  private final StudyMateApiService studyMateApiService;
  private final StudentService studentService;
  private final MatchingService matchingService;
  private final StudyGroupService studyGroupService;

  @GetMapping("/health")
  public String health() {
    return "StudyMate API is running";
  }

  /**
   * Creates a study group with the requesting student as its first member.
   *
   * @param apiKey the API key supplied by the caller
   * @param request the group details and creator's numeric database ID
   * @return 200 with the saved group, 401 for a missing or rejected key, 404 for a missing creator,
   *     or 400 with an error message for invalid group values
   */
  @PostMapping("/groups")
  public ResponseEntity<?> createStudyGroup(
      @RequestHeader(value = "X-API-KEY", required = false) final String apiKey,
      @RequestBody final CreateStudyGroupRequest request) {
    if (apiKey == null || apiKey.isBlank() || !studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    try {
      StudyGroup savedGroup = studyGroupService.createStudyGroup(request);
      return ResponseEntity.ok(savedGroup);
    } catch (NoSuchElementException exception) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND)
          .body(Map.of("error", exception.getMessage()));
    } catch (IllegalArgumentException exception) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST)
          .body(Map.of("error", exception.getMessage()));
    }
  }

  /**
   * Register a new student and generate their API key.
   *
   * <p>AI-assisted (OpenAI Codex), reviewed by Kevin Chuang. See README "AI Documentation".
   *
   * @param request the student's details
   * @return 201 with the registered student and API key, 400 if required details are missing or
   *     invalid, 409 if the student id is already registered
   */
  @PostMapping("/students")
  public ResponseEntity<?> registerStudent(@RequestBody RegisterStudentRequest request) {
    try {
      Student student = new Student();

      student.setStudentId(request.getStudentId());
      student.setName(request.getName());
      student.setEmail(request.getEmail());
      student.setSchool(request.getSchool());
      student.setMajor(request.getMajor());
      student.setYear(request.getYear());

      Student registeredStudent = studentService.registerStudent(student);

      RegisterStudentResponse response =
          new RegisterStudentResponse(
              registeredStudent.getId(),
              registeredStudent.getStudentId(),
              registeredStudent.getName(),
              registeredStudent.getEmail(),
              registeredStudent.getSchool(),
              registeredStudent.getMajor(),
              registeredStudent.getYear(),
              registeredStudent.getApiKey());

      return ResponseEntity.status(HttpStatus.CREATED).body(response);

    } catch (IllegalArgumentException e) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(e.getMessage());

    } catch (IllegalStateException e) {
      return ResponseEntity.status(HttpStatus.CONFLICT).body(e.getMessage());
    }
  }

  /**
   * Register a study preference for an existing student.
   *
   * @param apiKey caller's API key, validated against a registered student
   * @param preference the preference; its id must be an existing student's id
   * @return 201 with the saved preference, 401 if the API key is invalid, 400 if the preference has
   *     no id, 404 if no student exists for the id
   */
  @PostMapping("/")
  public ResponseEntity<Preference> addStudentStudyPreferences(
      @RequestHeader("X-API-KEY") final String apiKey, @RequestBody Preference preference)
      throws IOException {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    // Add the preference in the request body to the database
    // AI-fixed (Claude Code), reviewed by Ziyue Fang: missing student or
    // preference returns 404 (and a missing id 400) instead of a 500.
    try {
      Preference savedPreference = preferenceService.addStudentStudyPreferences(preference);
      return new ResponseEntity<>(savedPreference, HttpStatus.CREATED);
    } catch (IllegalArgumentException exception) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    } catch (NoSuchElementException exception) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
  }

  /**
   * Update a given student's study preference.
   *
   * @param apiKey caller's API key, validated against a registered student
   * @param id the student id, which is also the preference id
   * @param preference the new preference values
   * @return 200 with the updated preference, 401 if the API key is invalid, 404 if no preference
   *     exists for the id
   */
  @PutMapping("/{id}")
  public ResponseEntity<Preference> updateStudentStudyPreferences(
      @RequestHeader("X-API-KEY") final String apiKey,
      @PathVariable Long id,
      @RequestBody Preference preference)
      throws IOException {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    // update the study preference for this student
    // AI-fixed (Claude Code), reviewed by Ziyue Fang: missing student or
    // preference returns 404 (and a missing id 400) instead of a 500.
    try {
      Preference savedPreference = preferenceService.updateStudentStudyPreferences(id, preference);
      return new ResponseEntity<>(savedPreference, HttpStatus.OK);
    } catch (NoSuchElementException exception) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
  }

  /**
   * Retrieve a given student's study preference.
   *
   * @param apiKey caller's API key, validated against a registered student
   * @param id the student id, which is also the preference id
   * @return 200 with the preference, 401 if the API key is invalid, 404 if no preference exists for
   *     the id
   */
  @GetMapping("/{id}")
  public ResponseEntity<Preference> getStudentStudyPreferences(
      @RequestHeader("X-API-KEY") final String apiKey, @PathVariable Long id) throws IOException {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    // get the information stored in a student's study preferences
    // AI-fixed (Claude Code), reviewed by Ziyue Fang: missing student or
    // preference returns 404 (and a missing id 400) instead of a 500.
    try {
      Preference gottenPreference = preferenceService.getStudentStudyPreferences(id);
      return new ResponseEntity<>(gottenPreference, HttpStatus.OK);
    } catch (NoSuchElementException exception) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
  }

  /**
   * Find up to the top three study groups compatible with a student's registered preference. A
   * client may only request matches for its own student: the X-API-KEY must belong to the student
   * named by studentId. Ownership check AI-generated (Claude Code), reviewed by Hyunwoo Kang. See
   * README "AI Documentation".
   *
   * @param apiKey caller's API key, validated against a registered student
   * @param studentId id of the student requesting matches
   * @return 200 with the ranked list of compatible groups (possibly empty), 401 if the API key is
   *     invalid, 404 if the student does not exist, 403 if the API key belongs to a different
   *     student, 400 if the student has not registered a study preference
   */
  @GetMapping("/find")
  public ResponseEntity<?> findCompatibleStudyGroups(
      @RequestHeader("X-API-KEY") final String apiKey, @RequestParam final Long studentId) {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }
    // Find corresponding student object by ID
    Student student = studentService.findStudentById(studentId);
    // If corresponding student ID DNE
    if (student == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }
    // A client may only read matches for its own student
    if (!apiKey.equals(student.getApiKey())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }
    // If student preference is not registered
    if (student.getPreference() == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }
    // find compatible matches
    List<StudyGroup> matches = matchingService.findCompatibleStudyGroups(student);
    // Find compatible matches
    return ResponseEntity.status(HttpStatus.OK).body(matches);
  }

  /**
   * Join a student to a study group. A group no longer needs to be one of the student's current
   * compatible matches in order to join it; the match result is a recommendation, not a
   * requirement. A client may only join its own student: the X-API-KEY must belong to the student
   * named in the body. The seat is taken atomically, so concurrent joins never overfill a group.
   * Ownership check and race handling AI-generated (Claude Code), reviewed by Hyunwoo Kang. See
   * README "AI Documentation".
   *
   * @param apiKey api key
   * @param request body containing the student id and the target group id
   * @return 200 with the updated group on success (also if already a member), 401 if the API key is
   *     invalid, 400 if the body or either id is missing, the student or group does not exist, or
   *     the group cannot be joined, 403 if the API key belongs to a different student
   */
  @PostMapping("/join")
  public ResponseEntity<?> joinStudyGroup(
      @RequestHeader("X-API-KEY") final String apiKey,
      @RequestBody(required = false) final JoinGroupRequest request) {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    // Both ids are required; reject before touching the database
    if (request == null || request.getStudentId() == null || request.getGroupId() == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }

    Student student = studentService.findStudentById(request.getStudentId());
    StudyGroup studyGroup = studyGroupService.findStudyGroupById(request.getGroupId());

    // check either student or study group is valid
    if (student == null || studyGroup == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }

    // A client may only add its own student to a group
    if (!apiKey.equals(student.getApiKey())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    // idempotent retry: already a member, return success with the current group as-is
    if (studyGroupService.isMember(student, studyGroup)) {
      return ResponseEntity.status(HttpStatus.OK).body(studyGroup);
    }

    // check availability of the group size
    if (!studyGroupService.canJoin(studyGroup)) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }

    // null means another client took the last seat between the check above and the update
    StudyGroup joinedGroup =
        studyGroupService.joinGroupAtomically(student, studyGroup.getGroupId());
    if (joinedGroup == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }
    return ResponseEntity.status(HttpStatus.OK).body(joinedGroup);
  }

  /**
   * Remove a student from a study group. A student may only remove themselves: the X-API-KEY must
   * belong to the student named in the request body. Repeating the call after the student has
   * already left is safe and returns 200 with the current group, so clients can retry without
   * special handling. AI-generated (Claude Code), reviewed by Ziyue Fang. See README "AI
   * Documentation".
   *
   * @param apiKey api key of the caller
   * @param request body containing the student id and the group id
   * @return 200 with the updated group on success (also if not a member), 400 if the body or either
   *     id is missing, 401 if the API key is invalid, 403 if the API key belongs to a different
   *     student, 404 if the student or group does not exist
   */
  @PostMapping("/leave")
  public ResponseEntity<?> leaveStudyGroup(
      @RequestHeader("X-API-KEY") final String apiKey,
      @RequestBody(required = false) final LeaveGroupRequest request) {
    // Validate whether API key is valid
    if (!studyMateApiService.validateApiKey(apiKey)) {
      return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
    }

    // Both ids are required; reject before touching the database
    if (request == null || request.getStudentId() == null || request.getGroupId() == null) {
      return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
    }

    Student student = studentService.findStudentById(request.getStudentId());
    StudyGroup studyGroup = studyGroupService.findStudyGroupById(request.getGroupId());
    if (student == null || studyGroup == null) {
      return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
    }

    // Leaving is destructive, so a caller may only remove themselves
    if (!apiKey.equals(student.getApiKey())) {
      return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
    }

    // Idempotent retry: not a member (or already left), return the group unchanged
    if (!studyGroupService.isMember(student, studyGroup)) {
      return ResponseEntity.status(HttpStatus.OK).body(studyGroup);
    }

    StudyGroup updatedGroup = studyGroupService.leaveGroup(student, studyGroup);
    return ResponseEntity.status(HttpStatus.OK).body(updatedGroup);
  }
}
