package com.studymate.controller;

// AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah. See README "AI Documentation".

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.studymate.domain.Preference;
import com.studymate.service.InvalidPreferenceException;
import com.studymate.service.MatchingService;
import com.studymate.service.PreferenceService;
import com.studymate.service.StudentService;
import com.studymate.service.StudyGroupService;
import com.studymate.service.StudyMateApiService;
import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;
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
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Controller-level API tests for the study preference endpoints: POST /api/, PUT /api/{id} and
 * GET /api/{id}. All collaborators are mocked, so these tests check only the endpoint's decision
 * logic and status codes. Partition IDs (PA*) match the "Study Preference testing" table in the
 * README. PA13-PA16 (missing header, unreadable body, non-numeric id, wrong content type) are
 * rejected by Spring before the handler runs, so they are covered in {@code
 * PreferenceIntegrationTest}. These endpoints never return 409 (saving again replaces the
 * student's one preference) and do not return 403 yet (the owner check needs a change in {@code
 * ApiController}; see the README).
 */
@ExtendWith(MockitoExtension.class)
class PreferenceControllerTest {

  private static final String VALID_KEY = "valid-key";
  private static final String INVALID_KEY = "invalid-key";
  private static final Long STUDENT_ID = 1L;

  @Mock private PreferenceService preferenceService;
  @Mock private StudyMateApiService studyMateApiService;
  @Mock private StudentService studentService;
  @Mock private MatchingService matchingService;
  @Mock private StudyGroupService studyGroupService;

  @InjectMocks private ApiController apiController;

  private Preference preference;

  @BeforeEach
  void setUp() {
    preference = new Preference();
    preference.setId(STUDENT_ID);
    preference.setCourse("COMS4156");
    preference.setMeetingMode("ONLINE");
    preference.setPreferredGroupSize(3);
    preference.setStudyStyles(new ArrayList<>(List.of("Collaborative")));
    preference.setAvailableTimes(new ArrayList<>());
  }

  /** POST /api/: PA1-PA5. */
  @Nested
  class Create {

    /** PA1: key not issued to any student, including an empty key (B) -> 401. */
    @ParameterizedTest(name = "key \"{0}\"")
    @ValueSource(strings = {INVALID_KEY, ""})
    void unknownKeyReturnsUnauthorized(String key) throws Exception {
      when(studyMateApiService.validateApiKey(key)).thenReturn(false);

      ResponseEntity<Preference> response =
          apiController.addStudentStudyPreferences(key, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
      verifyNoInteractions(preferenceService);
    }

    /** PA2: valid key and valid values -> 201 with the saved preference. */
    @Test
    void validKeyAndValuesReturnCreated() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.addStudentStudyPreferences(preference)).thenReturn(preference);

      ResponseEntity<Preference> response =
          apiController.addStudentStudyPreferences(VALID_KEY, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
      assertThat(response.getBody()).isSameAs(preference);
    }

    /** PA3: no id in the body -> 400. */
    @Test
    void missingIdReturnsBadRequest() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      preference.setId(null);
      when(preferenceService.addStudentStudyPreferences(preference))
          .thenThrow(new IllegalArgumentException("id is required"));

      ResponseEntity<Preference> response =
          apiController.addStudentStudyPreferences(VALID_KEY, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    /** PA4: an invalid value (the service's rules PS5-PS9) -> 400. */
    @Test
    void invalidValueReturnsBadRequest() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      preference.setPreferredGroupSize(6);
      when(preferenceService.addStudentStudyPreferences(preference))
          .thenThrow(new InvalidPreferenceException("preferredGroupSize must be 2 to 5"));

      ResponseEntity<Preference> response =
          apiController.addStudentStudyPreferences(VALID_KEY, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }

    /** PA5: id of no student -> 404. */
    @Test
    void unknownStudentReturnsNotFound() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.addStudentStudyPreferences(preference))
          .thenThrow(new NoSuchElementException("Student not found"));

      ResponseEntity<Preference> response =
          apiController.addStudentStudyPreferences(VALID_KEY, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
  }

  /** PUT /api/{id}: PA6-PA9. */
  @Nested
  class Update {

    /** PA6: key not issued to any student -> 401, nothing changed. */
    @Test
    void unknownKeyReturnsUnauthorized() throws Exception {
      when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

      ResponseEntity<Preference> response =
          apiController.updateStudentStudyPreferences(INVALID_KEY, STUDENT_ID, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
      verifyNoInteractions(preferenceService);
    }

    /** PA7: valid key and valid values -> 200 with the updated preference. */
    @Test
    void validKeyAndValuesReturnOk() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.updateStudentStudyPreferences(STUDENT_ID, preference))
          .thenReturn(preference);

      ResponseEntity<Preference> response =
          apiController.updateStudentStudyPreferences(VALID_KEY, STUDENT_ID, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(response.getBody()).isSameAs(preference);
    }

    /**
     * PA8: an invalid value -> the handler lets InvalidPreferenceException through, and its
     * {@code @ResponseStatus} makes Spring answer 400 (checked over HTTP in {@code
     * PreferenceIntegrationTest.Update}).
     */
    @Test
    void invalidValueIsAnsweredWithBadRequest() {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      preference.setMeetingMode("online");
      when(preferenceService.updateStudentStudyPreferences(STUDENT_ID, preference))
          .thenThrow(new InvalidPreferenceException("unknown meetingMode"));

      assertThrows(
          InvalidPreferenceException.class,
          () -> apiController.updateStudentStudyPreferences(VALID_KEY, STUDENT_ID, preference));
      assertThat(InvalidPreferenceException.class.getAnnotation(ResponseStatus.class).value())
          .isEqualTo(HttpStatus.BAD_REQUEST);
    }

    /** PA9: no preference (or no student) for the id -> 404. */
    @Test
    void missingPreferenceReturnsNotFound() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.updateStudentStudyPreferences(STUDENT_ID, preference))
          .thenThrow(new NoSuchElementException("Preference not found"));

      ResponseEntity<Preference> response =
          apiController.updateStudentStudyPreferences(VALID_KEY, STUDENT_ID, preference);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
  }

  /** GET /api/{id}: PA10-PA12. */
  @Nested
  class Read {

    /** PA10: key not issued to any student -> 401, nothing read. */
    @Test
    void unknownKeyReturnsUnauthorized() throws Exception {
      when(studyMateApiService.validateApiKey(INVALID_KEY)).thenReturn(false);

      ResponseEntity<Preference> response =
          apiController.getStudentStudyPreferences(INVALID_KEY, STUDENT_ID);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
      verifyNoInteractions(preferenceService);
    }

    /** PA11: valid key -> 200 with the stored preference. */
    @Test
    void validKeyReturnsOk() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.getStudentStudyPreferences(STUDENT_ID)).thenReturn(preference);

      ResponseEntity<Preference> response =
          apiController.getStudentStudyPreferences(VALID_KEY, STUDENT_ID);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
      assertThat(response.getBody()).isSameAs(preference);
    }

    /** PA12: student has no preference -> 404. */
    @Test
    void missingPreferenceReturnsNotFound() throws Exception {
      when(studyMateApiService.validateApiKey(VALID_KEY)).thenReturn(true);
      when(preferenceService.getStudentStudyPreferences(STUDENT_ID))
          .thenThrow(new NoSuchElementException("Preference not found"));

      ResponseEntity<Preference> response =
          apiController.getStudentStudyPreferences(VALID_KEY, STUDENT_ID);

      assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
  }
}
