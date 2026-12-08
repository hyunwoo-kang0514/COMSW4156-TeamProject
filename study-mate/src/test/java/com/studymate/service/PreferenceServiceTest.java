package com.studymate.service;

// AI-generated (Claude): first version of the add/update/get tests.
// AI-generated (Claude Code), reviewed by Ziyue Fang: add tests for missing ids and students.
// AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: @Nested structure, invalid
// inputs, boundaries (PS5-PS8), unlimited time slots (PS9), not-found-before-validation (PS15),
// the class test (PS18), the allowed study styles, meeting mode ANY and the group-size maximum.
// See README "AI Documentation".

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.studymate.domain.Preference;
import com.studymate.domain.Student;
import com.studymate.domain.TimeSlot;
import com.studymate.repository.PreferenceRepository;
import com.studymate.repository.StudentRepository;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Unit tests for {@link PreferenceService}. Both repositories are Mockito mocks. Invalid values
 * throw {@link InvalidPreferenceException} (answered with 400); a missing id throws a plain
 * {@link IllegalArgumentException}. Partition IDs
 * (PS*) match the "Study Preference testing" table in the README. The value rules (PS5-PS9) are
 * tested through {@code addStudentStudyPreferences}; PS14 checks that the update uses the same
 * rules.
 */
@ExtendWith(MockitoExtension.class)
class PreferenceServiceTest {

  private static final long STUDENT_ID = 1L;

  @Mock private PreferenceRepository preferenceRepository;

  @Mock private StudentRepository studentRepository;

  @InjectMocks private PreferenceService preferenceService;

  /** PS1-PS4: creating or replacing a preference. */
  @Nested
  class Add {

    /** PS1: valid values, no preference yet -> saved with the student attached. */
    @Test
    void newPreferenceCopiesValuesAndAttachesStudent() {
      Student student = mock(Student.class);
      stubAddLookups(student, Optional.empty());
      stubSaveReturnsArgument();

      Preference result = preferenceService.addStudentStudyPreferences(valid(STUDENT_ID));

      assertSame(student, result.getStudent());
      assertEquals("COMS4156", result.getCourse());
      assertEquals("ONLINE", result.getMeetingMode());
      assertEquals(3, result.getPreferredGroupSize());
      assertEquals(List.of("Collaborative"), result.getStudyStyles());
      assertEquals(1, result.getAvailableTimes().size());
      assertEquals(DayOfWeek.MONDAY, result.getAvailableTimes().get(0).getDay());
    }

    /** PS2: a preference already exists -> the same entity is updated and saved. */
    @Test
    void existingPreferenceIsReplacedInPlace() {
      Preference input = valid(STUDENT_ID);
      input.setCourse("MATH200");
      input.setMeetingMode("HYBRID");
      Preference existing = valid(STUDENT_ID);
      stubAddLookups(mock(Student.class), Optional.of(existing));
      when(preferenceRepository.save(existing)).thenReturn(existing);

      Preference result = preferenceService.addStudentStudyPreferences(input);

      assertSame(existing, result);
      assertEquals("MATH200", result.getCourse());
      assertEquals("HYBRID", result.getMeetingMode());
      verify(preferenceRepository).save(existing);
    }

    /** PS3: no id -> IllegalArgumentException, nothing looked up or saved. */
    @Test
    void missingIdThrows() {
      assertThrows(
          IllegalArgumentException.class,
          () -> preferenceService.addStudentStudyPreferences(valid(null)));

      verify(studentRepository, never()).findById(any());
      verify(preferenceRepository, never()).save(any());
    }

    /** PS4: id of no student -> NoSuchElementException, nothing saved. */
    @Test
    void studentNotFoundThrows() {
      when(studentRepository.findById(8L)).thenReturn(Optional.empty());

      NoSuchElementException ex =
          assertThrows(
              NoSuchElementException.class,
              () -> preferenceService.addStudentStudyPreferences(valid(8L)));

      assertEquals("Student not found for studentId 8", ex.getMessage());
      verify(preferenceRepository, never()).save(any());
    }

    /** PS15: unknown student with invalid values -> not found wins over invalid. */
    @Test
    void unknownStudentIsReportedBeforeInvalidValues() {
      when(studentRepository.findById(8L)).thenReturn(Optional.empty());
      Preference input = valid(8L);
      input.setCourse(" ");

      assertThrows(
          NoSuchElementException.class, () -> preferenceService.addStudentStudyPreferences(input));
    }
  }

  /** PS5-PS10: the value rules shared by add and update, and unlimited time slots (PS9). */
  @Nested
  class ValueRules {

    private Preference existing;

    @BeforeEach
    void stubLookups() {
      existing = valid(STUDENT_ID);
      stubAddLookups(mock(Student.class), Optional.of(existing));
      lenient().when(preferenceRepository.save(any())).thenAnswer(call -> call.getArgument(0));
    }

    /** PS5a: course missing, empty or only spaces -> rejected. */
    @ParameterizedTest(name = "course \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {" ", "\t "})
    void blankCourseIsRejected(String course) {
      Preference input = valid(STUDENT_ID);
      input.setCourse(course);

      assertRejectedAndUnchanged(input);
    }

    /** PS5b: course length 1 (B) and 255 (B) accepted; surrounding spaces trimmed. */
    @ParameterizedTest(name = "course length {0}")
    @ValueSource(ints = {1, 255})
    void courseAtLengthBoundariesIsAccepted(int length) {
      Preference input = valid(STUDENT_ID);
      String course = "c".repeat(length);
      input.setCourse("  " + course + "  ");

      assertEquals(course, preferenceService.addStudentStudyPreferences(input).getCourse());
    }

    /** PS5c: course length 256 (B, just above the column size) -> rejected. */
    @Test
    void courseJustAboveMaximumLengthIsRejected() {
      Preference input = valid(STUDENT_ID);
      input.setCourse("c".repeat(256));

      assertRejectedAndUnchanged(input);
    }

    /** PS6a: each of the four meeting modes accepted. */
    @ParameterizedTest(name = "mode {0}")
    @ValueSource(strings = {"IN_PERSON", "ONLINE", "HYBRID", "ANY"})
    void knownMeetingModesAreAccepted(String mode) {
      Preference input = valid(STUDENT_ID);
      input.setMeetingMode(mode);

      assertEquals(mode, preferenceService.addStudentStudyPreferences(input).getMeetingMode());
    }

    /** PS6b: missing, empty, wrong case, spelling variant or unknown mode -> rejected. */
    @ParameterizedTest(name = "mode \"{0}\"")
    @NullAndEmptySource
    @ValueSource(strings = {"online", "any", "in-person", "IN PERSON", " ONLINE", "REMOTE"})
    void unknownMeetingModeIsRejected(String mode) {
      Preference input = valid(STUDENT_ID);
      input.setMeetingMode(mode);

      assertRejectedAndUnchanged(input);
    }

    /** PS7a: group size 2 (B lowest), 3 and 5 (B highest, one less than the maximum of 6). */
    @ParameterizedTest(name = "size {0}")
    @ValueSource(ints = {2, 3, 5})
    void groupSizeInRangeIsAccepted(int size) {
      Preference input = valid(STUDENT_ID);
      input.setPreferredGroupSize(size);

      assertEquals(
          size, preferenceService.addStudentStudyPreferences(input).getPreferredGroupSize());
    }

    /**
     * PS7b: group size 1 (B below), 0 (missing in JSON), -1, Integer.MIN_VALUE, 6 (B, equal to the
     * maximum group size), 7 and Integer.MAX_VALUE -> rejected.
     */
    @ParameterizedTest(name = "size {0}")
    @ValueSource(ints = {1, 0, -1, Integer.MIN_VALUE, 6, 7, Integer.MAX_VALUE})
    void groupSizeOutsideRangeIsRejected(int size) {
      Preference input = valid(STUDENT_ID);
      input.setPreferredGroupSize(size);

      assertRejectedAndUnchanged(input);
    }

    /** PS8a: each of the eleven allowed styles accepted on its own. */
    @ParameterizedTest(name = "style {0}")
    @ValueSource(
        strings = {
          "Online",
          "In person",
          "Alone",
          "With music",
          "Collaborative",
          "Practice tests",
          "Flashcards",
          "Discussion",
          "Practice",
          "Focused",
          "Independent"
        })
    void eachAllowedStudyStyleIsAccepted(String style) {
      Preference input = valid(STUDENT_ID);
      input.setStudyStyles(new ArrayList<>(List.of(style)));

      assertEquals(
          List.of(style), preferenceService.addStudentStudyPreferences(input).getStudyStyles());
    }

    /**
     * PS8a: any letter case is accepted and stored as sent, only trimmed, in order (so
     * "DISCUSSION" still matches groups that use "DISCUSSION").
     */
    @Test
    void studyStylesAreStoredAsSentAndTrimmed() {
      Preference input = valid(STUDENT_ID);
      input.setStudyStyles(
          new ArrayList<>(List.of(" flashcards ", "DISCUSSION", "focused", "independent")));

      assertEquals(
          List.of("flashcards", "DISCUSSION", "focused", "independent"),
          preferenceService.addStudentStudyPreferences(input).getStudyStyles());
    }

    /** PS8a: all eleven styles at once (B: the largest list without a duplicate). */
    @Test
    void allElevenStudyStylesAtOnceAreAccepted() {
      Preference input = valid(STUDENT_ID);
      input.setStudyStyles(new ArrayList<>(PreferenceService.STUDY_STYLES));

      assertEquals(
          PreferenceService.STUDY_STYLES,
          preferenceService.addStudentStudyPreferences(input).getStudyStyles());
    }

    /** PS8b: style list missing or empty -> rejected. */
    @ParameterizedTest(name = "styles {0}")
    @NullAndEmptySource
    void missingStudyStylesAreRejected(List<String> styles) {
      Preference input = valid(STUDENT_ID);
      input.setStudyStyles(styles);

      assertRejectedAndUnchanged(input);
    }

    /**
     * PS8c: a null, empty or blank entry, a style that is not one of the eleven (including near
     * misses), or a duplicate (also in another letter case) -> rejected. Entries are separated by
     * "|"; "NULL" stands for a null entry.
     */
    @ParameterizedTest(name = "styles [{0}]")
    @ValueSource(
        strings = {
          "NULL",
          "Flashcards|NULL",
          "",
          " ",
          "focus",
          "Independant",
          "Discussions",
          "Practice test",
          "Flash cards",
          "Inperson",
          "Flashcards|Flashcards",
          "Flashcards|flashcards",
          "DISCUSSION|discussion"
        })
    void invalidStudyStyleEntriesAreRejected(String encoded) {
      Preference input = valid(STUDENT_ID);
      input.setStudyStyles(decodeStyles(encoded));

      assertRejectedAndUnchanged(input);
    }

    /** PS9a: ordinary slots, a 1-minute slot (B) and a whole day 00:00-23:59 (B) accepted. */
    @ParameterizedTest(name = "{0} {1}-{2} and {3} {4}-{5}")
    @CsvSource({
      "MONDAY, 14:00, 14:01, MONDAY, 15:00, 16:00",
      "MONDAY, 00:00, 23:59, TUESDAY, 00:00, 23:59",
      "MONDAY, 14:00, 15:00, MONDAY, 15:00, 16:00",
      "MONDAY, 14:00, 16:00, FRIDAY, 14:00, 16:00"
    })
    void validTimeSlotsAreAccepted(
        DayOfWeek firstDay,
        LocalTime firstStart,
        LocalTime firstEnd,
        DayOfWeek secondDay,
        LocalTime secondStart,
        LocalTime secondEnd) {
      Preference input = valid(STUDENT_ID);
      input.setAvailableTimes(
          new ArrayList<>(
              List.of(
                  slot(firstDay, firstStart, firstEnd), slot(secondDay, secondStart, secondEnd))));

      List<TimeSlot> saved =
          preferenceService.addStudentStudyPreferences(input).getAvailableTimes();

      assertEquals(2, saved.size());
      assertEquals(secondEnd, saved.get(1).getEndTime());
    }

    /**
     * PS9b: time slots are not limited. A zero-length slot, a slot that ends before it starts,
     * overlapping slots, a slot with missing fields, an empty list and no list are all stored as
     * sent.
     */
    @ParameterizedTest(name = "slots: {0}")
    @ValueSource(
        strings = {"zero-length", "reversed", "overlapping", "incomplete", "empty", "null"})
    void timeSlotsAreNotLimited(String slots) {
      Preference input = valid(STUDENT_ID);
      input.setAvailableTimes(unusualSlots(slots));

      Preference saved = preferenceService.addStudentStudyPreferences(input);

      assertEquals(input.getAvailableTimes(), saved.getAvailableTimes());
    }

    /** PS10: rejected -> InvalidPreferenceException, nothing saved, stored values unchanged. */
    private void assertRejectedAndUnchanged(Preference input) {
      assertThrows(
          InvalidPreferenceException.class,
          () -> preferenceService.addStudentStudyPreferences(input));

      verify(preferenceRepository, never()).save(any());
      assertEquals("COMS4156", existing.getCourse());
      assertEquals("ONLINE", existing.getMeetingMode());
      assertEquals(3, existing.getPreferredGroupSize());
      assertEquals(List.of("Collaborative"), existing.getStudyStyles());
    }
  }

  /** PS11-PS15: updating an existing preference. */
  @Nested
  class Update {

    /** PS11: valid values -> every field copied and the student attached. */
    @Test
    void copiesAllFieldsAndAttachesStudent() {
      Preference newValues = valid(STUDENT_ID);
      newValues.setCourse("MATH200");
      newValues.setMeetingMode("IN_PERSON");
      newValues.setPreferredGroupSize(5);
      newValues.setStudyStyles(new ArrayList<>(List.of("Flashcards")));
      newValues.setAvailableTimes(
          new ArrayList<>(
              List.of(slot(DayOfWeek.TUESDAY, LocalTime.of(10, 0), LocalTime.of(12, 0)))));
      Preference existing = valid(STUDENT_ID);
      when(preferenceRepository.findById(STUDENT_ID)).thenReturn(Optional.of(existing));
      Student student = mock(Student.class);
      when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
      when(preferenceRepository.save(existing)).thenReturn(existing);

      Preference result = preferenceService.updateStudentStudyPreferences(STUDENT_ID, newValues);

      assertEquals("MATH200", result.getCourse());
      assertEquals("IN_PERSON", result.getMeetingMode());
      assertEquals(5, result.getPreferredGroupSize());
      assertEquals(List.of("Flashcards"), result.getStudyStyles());
      assertEquals(DayOfWeek.TUESDAY, result.getAvailableTimes().get(0).getDay());
      assertSame(student, result.getStudent());
      verify(preferenceRepository).save(existing);
    }

    /** PS11: the id in the body is ignored; the stored id is kept. */
    @Test
    void keepsOriginalId() {
      Preference existing = valid(7L);
      when(preferenceRepository.findById(7L)).thenReturn(Optional.of(existing));
      when(studentRepository.findById(7L)).thenReturn(Optional.of(mock(Student.class)));
      when(preferenceRepository.save(existing)).thenReturn(existing);

      Preference result = preferenceService.updateStudentStudyPreferences(7L, valid(999L));

      assertEquals(7L, result.getId());
    }

    /** PS12: no preference for the id -> NoSuchElementException, student not looked up. */
    @Test
    void preferenceNotFoundThrows() {
      when(preferenceRepository.findById(99L)).thenReturn(Optional.empty());

      NoSuchElementException ex =
          assertThrows(
              NoSuchElementException.class,
              () -> preferenceService.updateStudentStudyPreferences(99L, valid(99L)));

      assertEquals("Preference not found for studentId 99", ex.getMessage());
      verify(studentRepository, never()).findById(any());
      verify(preferenceRepository, never()).save(any());
    }

    /** PS13: preference exists but the student does not -> NoSuchElementException. */
    @Test
    void studentNotFoundThrows() {
      when(preferenceRepository.findById(5L)).thenReturn(Optional.of(valid(5L)));
      when(studentRepository.findById(5L)).thenReturn(Optional.empty());

      NoSuchElementException ex =
          assertThrows(
              NoSuchElementException.class,
              () -> preferenceService.updateStudentStudyPreferences(5L, valid(5L)));

      assertEquals("Student not found for studentId 5", ex.getMessage());
      verify(preferenceRepository, never()).save(any());
    }

    /** PS14: invalid values (size 1, B) -> rejected with the same rules, existing unchanged. */
    @Test
    void invalidValuesAreRejectedAndExistingIsUnchanged() {
      Preference existing = valid(STUDENT_ID);
      when(preferenceRepository.findById(STUDENT_ID)).thenReturn(Optional.of(existing));
      when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(mock(Student.class)));
      Preference newValues = valid(STUDENT_ID);
      newValues.setCourse("MATH200");
      newValues.setPreferredGroupSize(1);

      assertThrows(
          InvalidPreferenceException.class,
          () -> preferenceService.updateStudentStudyPreferences(STUDENT_ID, newValues));

      assertEquals("COMS4156", existing.getCourse());
      assertEquals(3, existing.getPreferredGroupSize());
      verify(preferenceRepository, never()).save(any());
    }

    /** PS15: missing preference with invalid values -> not found wins over invalid. */
    @Test
    void missingPreferenceIsReportedBeforeInvalidValues() {
      when(preferenceRepository.findById(99L)).thenReturn(Optional.empty());

      assertThrows(
          NoSuchElementException.class,
          () -> preferenceService.updateStudentStudyPreferences(99L, new Preference()));
    }
  }

  /** PS16-PS17: reading a preference. */
  @Nested
  class Get {

    /** PS16: preference exists -> returned as stored. */
    @Test
    void returnsPreference() {
      Preference stored = valid(STUDENT_ID);
      when(preferenceRepository.findById(STUDENT_ID)).thenReturn(Optional.of(stored));

      assertSame(stored, preferenceService.getStudentStudyPreferences(STUDENT_ID));
    }

    /** PS17: no preference for the id -> NoSuchElementException. */
    @Test
    void notFoundThrows() {
      when(preferenceRepository.findById(42L)).thenReturn(Optional.empty());

      NoSuchElementException ex =
          assertThrows(
              NoSuchElementException.class,
              () -> preferenceService.getStudentStudyPreferences(42L));

      assertEquals("Preference not found for studentId 42", ex.getMessage());
    }
  }

  /**
   * PS18 (class test): add, get, a rejected update and a valid update work together through the
   * public methods. The preference repository is backed by a map, so each call sees what the
   * earlier ones stored.
   */
  @Nested
  class Lifecycle {

    private final Map<Long, Preference> table = new HashMap<>();

    @BeforeEach
    void backRepositoryWithMap() {
      when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(mock(Student.class)));
      when(preferenceRepository.findById(STUDENT_ID))
          .thenAnswer(call -> Optional.ofNullable(table.get(STUDENT_ID)));
      when(preferenceRepository.save(any()))
          .thenAnswer(
              call -> {
                Preference saved = call.getArgument(0);
                table.put(STUDENT_ID, saved);
                return saved;
              });
    }

    /** PS18: add -> get -> rejected update -> valid update -> get. */
    @Test
    void addGetUpdateAndRejectedUpdateWorkTogether() {
      preferenceService.addStudentStudyPreferences(valid(STUDENT_ID));
      assertEquals(
          "COMS4156", preferenceService.getStudentStudyPreferences(STUDENT_ID).getCourse());

      Preference invalid = valid(STUDENT_ID);
      invalid.setMeetingMode("online");
      assertThrows(
          InvalidPreferenceException.class,
          () -> preferenceService.updateStudentStudyPreferences(STUDENT_ID, invalid));
      assertEquals(
          "ONLINE", preferenceService.getStudentStudyPreferences(STUDENT_ID).getMeetingMode());

      Preference changed = valid(STUDENT_ID);
      changed.setPreferredGroupSize(4);
      preferenceService.updateStudentStudyPreferences(STUDENT_ID, changed);
      assertEquals(
          4, preferenceService.getStudentStudyPreferences(STUDENT_ID).getPreferredGroupSize());
      assertEquals(1, table.size());
    }
  }

  /** A valid preference: COMS4156, ONLINE, size 3, Collaborative, Monday 14:00-16:00. */
  private static Preference valid(Long id) {
    Preference preference = new Preference();
    preference.setId(id);
    preference.setCourse("COMS4156");
    preference.setMeetingMode("ONLINE");
    preference.setPreferredGroupSize(3);
    preference.setStudyStyles(new ArrayList<>(List.of("Collaborative")));
    preference.setAvailableTimes(
        new ArrayList<>(List.of(slot(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(16, 0)))));
    return preference;
  }

  /** Builds the unusual slot lists of PS9b: zero-length, reversed, overlapping, ... or null. */
  private static List<TimeSlot> unusualSlots(String kind) {
    if ("zero-length".equals(kind)) {
      return new ArrayList<>(
          List.of(slot(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(14, 0))));
    }
    if ("reversed".equals(kind)) {
      return new ArrayList<>(
          List.of(slot(DayOfWeek.MONDAY, LocalTime.of(16, 0), LocalTime.of(14, 0))));
    }
    if ("overlapping".equals(kind)) {
      return new ArrayList<>(
          List.of(
              slot(DayOfWeek.MONDAY, LocalTime.of(14, 0), LocalTime.of(15, 0)),
              slot(DayOfWeek.MONDAY, LocalTime.of(14, 59), LocalTime.of(16, 0))));
    }
    if ("incomplete".equals(kind)) {
      return new ArrayList<>(List.of(slot(null, LocalTime.of(14, 0), null)));
    }
    if ("empty".equals(kind)) {
      return new ArrayList<>();
    }
    return null;
  }

  private static TimeSlot slot(DayOfWeek day, LocalTime start, LocalTime end) {
    TimeSlot slot = new TimeSlot();
    slot.setDay(day);
    slot.setStartTime(start);
    slot.setEndTime(end);
    return slot;
  }

  /** Splits "a|b" into styles; "NULL" is a null entry. */
  private static List<String> decodeStyles(String encoded) {
    List<String> styles = new ArrayList<>();
    for (String part : encoded.split("\\|", -1)) {
      styles.add("NULL".equals(part) ? null : part);
    }
    return styles;
  }

  private void stubAddLookups(Student student, Optional<Preference> stored) {
    when(studentRepository.findById(STUDENT_ID)).thenReturn(Optional.of(student));
    when(preferenceRepository.findById(STUDENT_ID)).thenReturn(stored);
  }

  private void stubSaveReturnsArgument() {
    when(preferenceRepository.save(any())).thenAnswer(call -> call.getArgument(0));
  }
}