package com.studymate.service;

import com.studymate.domain.Preference;
import com.studymate.domain.Student;
import com.studymate.repository.PreferenceRepository;
import com.studymate.repository.StudentRepository;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates, updates, and retrieves student study preferences. */
@AllArgsConstructor
@Service
public class PreferenceService {

  /** Smallest group a preference may ask for; matches the minimum of POST /api/groups. */
  static final int MIN_GROUP_SIZE = 2;

  /**
   * Maximum size of a study group. The preferred group size must be less than this, so a
   * preference asks for 2 to 5 people.
   */
  static final int MAX_GROUP_SIZE = 6;

  /** Longest course accepted; the database column holds 255 characters. */
  static final int MAX_TEXT_LENGTH = 255;

  /**
   * The four meeting modes. IN_PERSON, ONLINE and HYBRID are the modes a group can have; ANY means
   * the student is fine with all three. Note: MatchingService still compares modes exactly, so
   * until it expands ANY to the three group modes, a preference with ANY matches no group.
   */
  static final Set<String> MEETING_MODES = Set.of("IN_PERSON", "ONLINE", "HYBRID", "ANY");

  /** The only study styles a preference may use (compared ignoring letter case). */
  static final List<String> STUDY_STYLES =
      List.of(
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
          "Independent");

  private final PreferenceRepository preferenceRepository;
  private final StudentRepository studentRepository;

  /**
   * Saves a student's study preferences, replacing any existing ones for that student.
   *
   * <p>The preference shares its primary key with the student, so the student named by the
   * preference's id is looked up and attached before saving. Hibernate derives the key from that
   * student, which is why the values are copied onto a fresh (or the existing) entity instead of
   * saving the request object with its id preset.
   *
   * <p>The student is looked up before the values are checked, so an unknown student is reported
   * as not found even when the values are also invalid.
   *
   * @param preference the preferences to save; its id must be an existing student's id
   * @return the saved preference
   * @throws IllegalArgumentException if the preference has no id
   * @throws InvalidPreferenceException if any value is invalid; the rules are listed on
   *     copyValidValues
   * @throws NoSuchElementException if no student exists for the id
   */
  @Transactional
  public Preference addStudentStudyPreferences(Preference preference) {
    // AI-fixed (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".
    if (preference.getId() == null) {
      throw new IllegalArgumentException("id is required and must be an existing student id.");
    }
    Long id = preference.getId();
    Student student =
        studentRepository
            .findById(id)
            .orElseThrow(() -> new NoSuchElementException("Student not found for studentId " + id));
    Preference target = preferenceRepository.findById(id).orElseGet(Preference::new);
    // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: input validation.
    copyValidValues(preference, target);
    target.setStudent(student);
    return preferenceRepository.save(target);
  }

  /**
   * Updates a student's study preferences. The studentId is not changed.
   *
   * <p>The preference and student are looked up before the values are checked, so a missing one
   * is reported as not found even when the values are also invalid.
   *
   * @param id the studentId to update
   * @param preference the new values
   * @return the updated preference
   * @throws NoSuchElementException if no preference or student exists for the id
   * @throws InvalidPreferenceException if any value is invalid (answered with 400); the rules are
   *     listed on copyValidValues
   */
  // Partially AI-fixed (Claude)
  public Preference updateStudentStudyPreferences(Long id, Preference preference) {
    // AI-fixed (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".
    Preference updatedPreference =
        preferenceRepository
            .findById(id)
            .orElseThrow(
                () -> new NoSuchElementException("Preference not found for studentId " + id));
    Student student =
        studentRepository
            .findById(id)
            .orElseThrow(() -> new NoSuchElementException("Student not found for studentId " + id));
    // AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah: input validation.
    copyValidValues(preference, updatedPreference);
    updatedPreference.setStudent(student);
    Preference savedPreference = preferenceRepository.save(updatedPreference);
    return savedPreference;
  }

  /**
   * Retrieves a student's study preferences.
   *
   * @param id the studentId to look up
   * @return the stored preference
   * @throws NoSuchElementException if no preference exists for the id
   */
  public Preference getStudentStudyPreferences(Long id) {
    // AI-fixed (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".
    Preference gottenPreference =
        preferenceRepository
            .findById(id)
            .orElseThrow(
                () -> new NoSuchElementException("Preference not found for studentId " + id));
    return gottenPreference;
  }

  /**
   * Checks every preference value and copies the cleaned values onto {@code target}. Nothing is
   * copied unless all values are valid, so a rejected request leaves {@code target} unchanged.
   *
   * <p>The rules: the course is required (1 to 255 characters after trimming); the meeting mode is
   * exactly IN_PERSON, ONLINE, HYBRID or ANY; the preferred group size is at least 2 and less than
   * the maximum group size of 6; and there is at least one study style, each one of {@link
   * #STUDY_STYLES} in any letter case, with no duplicates. Styles are stored as sent, only
   * trimmed, so they still match groups that use the same spelling. The available time slots are
   * not limited and are stored as sent (times that are not valid 24-hour times, such as 25:00, are
   * still rejected by Spring when the JSON is read).
   *
   * <p>AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah.
   *
   * @param source the values sent by the caller
   * @param target the entity that receives the cleaned values
   * @throws InvalidPreferenceException if any value breaks a rule above (answered with 400)
   */
  private void copyValidValues(Preference source, Preference target) {
    String course = requireText(source.getCourse(), "course");
    String meetingMode = source.getMeetingMode();
    if (meetingMode == null || !MEETING_MODES.contains(meetingMode)) {
      throw new InvalidPreferenceException(
          "meetingMode must be IN_PERSON, ONLINE, HYBRID, or ANY.");
    }
    int groupSize = source.getPreferredGroupSize();
    if (groupSize < MIN_GROUP_SIZE || groupSize >= MAX_GROUP_SIZE) {
      throw new InvalidPreferenceException(
          "preferredGroupSize must be at least "
              + MIN_GROUP_SIZE
              + " and less than the maximum group size of "
              + MAX_GROUP_SIZE
              + ".");
    }
    List<String> studyStyles = copyValidStudyStyles(source.getStudyStyles());

    target.setCourse(course);
    target.setMeetingMode(meetingMode);
    target.setPreferredGroupSize(groupSize);
    target.setStudyStyles(studyStyles);
    target.setAvailableTimes(source.getAvailableTimes());
  }

  /**
   * Validates study styles against {@link #STUDY_STYLES} and returns them trimmed.
   *
   * <p>AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah.
   *
   * @param studyStyles the requested study styles
   * @return the trimmed styles, unique ignoring case, in the requested order
   * @throws InvalidPreferenceException if the list is missing or empty, or a style is blank, not
   *     one of the allowed styles, or repeated
   */
  private List<String> copyValidStudyStyles(List<String> studyStyles) {
    if (studyStyles == null || studyStyles.isEmpty()) {
      throw new InvalidPreferenceException("At least one study style is required.");
    }
    List<String> copies = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    for (String style : studyStyles) {
      String trimmed = requireText(style, "studyStyles entry");
      if (!seen.add(allowedStyle(trimmed))) {
        throw new InvalidPreferenceException("Study styles must not contain duplicates.");
      }
      copies.add(trimmed);
    }
    return copies;
  }

  /**
   * Finds the allowed study style that matches the given text, ignoring letter case.
   *
   * <p>AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah.
   *
   * @param style a trimmed, non-blank style
   * @return the matching entry of STUDY_STYLES, used to spot duplicates in another letter case
   * @throws InvalidPreferenceException if the text is not one of {@link #STUDY_STYLES}
   */
  private String allowedStyle(String style) {
    for (String allowed : STUDY_STYLES) {
      if (allowed.equalsIgnoreCase(style)) {
        return allowed;
      }
    }
    throw new InvalidPreferenceException("Study style must be one of " + STUDY_STYLES + ".");
  }

  /**
   * Requires non-blank text of at most {@link #MAX_TEXT_LENGTH} characters after trimming.
   *
   * <p>AI-generated (Claude app), reviewed by Ugorji Benjamin Barrah.
   *
   * @param value the text to check
   * @param fieldName the field named in the error message
   * @return the trimmed text
   * @throws InvalidPreferenceException if the text is missing, blank, or too long
   */
  private String requireText(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new InvalidPreferenceException(fieldName + " is required and must not be blank.");
    }
    String trimmed = value.trim();
    if (trimmed.codePointCount(0, trimmed.length()) > MAX_TEXT_LENGTH) {
      throw new InvalidPreferenceException(
          fieldName + " must be at most " + MAX_TEXT_LENGTH + " characters.");
    }
    return trimmed;
  }
}
