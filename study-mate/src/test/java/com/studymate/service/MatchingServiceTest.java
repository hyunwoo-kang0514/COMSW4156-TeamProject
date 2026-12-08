package com.studymate.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

import com.studymate.domain.Preference;
import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.domain.TimeSlot;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/** Unit tests for scoring and ranking in {@link MatchingService}. */
@ExtendWith(MockitoExtension.class)
public class MatchingServiceTest {

  @Mock private StudyGroupService studyGroupService;

  @InjectMocks private MatchingService matchingService;

  private Student student;
  private Student student2;
  private StudyGroup studyGroup;
  private StudyGroup studyGroup2;
  private StudyGroup studyGroup3;
  private TimeSlot timeSlot;
  private TimeSlot timeSlot2;

  @BeforeEach
  void setUp() {
    // time slot 1
    timeSlot = new TimeSlot();
    timeSlot.setDay(DayOfWeek.MONDAY);
    timeSlot.setStartTime(LocalTime.of(14, 0));
    timeSlot.setEndTime(LocalTime.of(16, 0));
    // time slot 2
    timeSlot2 = new TimeSlot();
    timeSlot2.setDay(DayOfWeek.THURSDAY);
    timeSlot2.setStartTime(LocalTime.of(18, 30));
    timeSlot2.setEndTime(LocalTime.of(20, 30));
    List<TimeSlot> timeslots = new ArrayList<>();
    timeslots.add(timeSlot);
    timeslots.add(timeSlot2);

    // student 1
    student = new Student();
    student.setId(1L);
    student.setStudentId("hk3382");
    student.setName("Harry");
    student.setEmail("harry@example.com");
    student.setSchool("Columbia");
    student.setMajor("Computer Science");
    student.setYear(4);
    student.setApiKey("valid-key1");

    // student 2
    student2 = new Student();
    student2.setId(2L);
    student2.setStudentId("jw2022");
    student2.setName("Jun");
    student2.setEmail("Jun@example.com");
    student2.setSchool("Columbia");
    student2.setMajor("Computer Science");
    student2.setYear(3);
    student2.setApiKey("valid-key2");

    // study group 1
    studyGroup = new StudyGroup();
    studyGroup.setGroupId(1L);
    studyGroup.setName("COMS 4156 Study Group");
    studyGroup.setSchool("Columbia");
    studyGroup.setCourse("COMS4156");
    List<String> membersIds = new ArrayList<>();
    membersIds.add(student.getStudentId());
    membersIds.add(student2.getStudentId());
    studyGroup.setMemberIds(membersIds);
    studyGroup.setMaxMembers(4);
    studyGroup.setNumMembers(2);
    studyGroup.setSchedules(timeslots);
    List<String> styles = new ArrayList<>();
    styles.add("collaborative");
    styles.add("focused");
    studyGroup.setStudyStyles(styles);
    studyGroup.setMeetingMode("in-person");
    studyGroup.setRecruiting(true);

    // study group 3
    studyGroup3 = new StudyGroup();
    studyGroup3.setGroupId(3L);
    studyGroup3.setName("I love ASE");
    studyGroup3.setSchool("Columbia");
    studyGroup3.setCourse("COMS4156");
    studyGroup3.setMemberIds(new ArrayList<>(membersIds));
    studyGroup3.setMaxMembers(10);
    studyGroup3.setNumMembers(5);
    studyGroup3.setSchedules(timeslots);
    List<String> styles3 = new ArrayList<>();
    styles3.add("focused");
    studyGroup3.setStudyStyles(styles3);
    studyGroup3.setMeetingMode("in-person");
    studyGroup3.setRecruiting(true);

    // study group 2
    studyGroup2 = new StudyGroup();
    studyGroup2.setGroupId(2L);
    studyGroup2.setName("COMS 4111 Study Group");
    studyGroup2.setSchool("Columbia");
    studyGroup2.setCourse("COMS4111");
    List<String> memberIds2 = new ArrayList<>();
    memberIds2.add(student2.getStudentId());
    studyGroup2.setMemberIds(memberIds2);
    studyGroup2.setMaxMembers(3);
    studyGroup2.setNumMembers(1);
    TimeSlot group2TimeSlot1 = new TimeSlot();
    group2TimeSlot1.setDay(DayOfWeek.TUESDAY);
    group2TimeSlot1.setStartTime(LocalTime.of(15, 0));
    group2TimeSlot1.setEndTime(LocalTime.of(17, 0));
    List<TimeSlot> timeSlots2 = new ArrayList<>();
    timeSlots2.add(group2TimeSlot1);
    TimeSlot group2TimeSlot2 = new TimeSlot();
    group2TimeSlot2.setDay(DayOfWeek.FRIDAY);
    group2TimeSlot2.setStartTime(LocalTime.of(10, 0));
    group2TimeSlot2.setEndTime(LocalTime.of(12, 0));
    timeSlots2.add(group2TimeSlot2);
    studyGroup2.setSchedules(timeSlots2);
    List<String> styles2 = new ArrayList<>();
    styles2.add("independent");
    styles2.add("focused");
    studyGroup2.setStudyStyles(styles2);
    studyGroup2.setMeetingMode("online");
    studyGroup2.setRecruiting(true);
  }

  /** Helper: builds a weekly time slot. */
  private TimeSlot slot(DayOfWeek day, int startHour, int startMin, int endHour, int endMin) {
    TimeSlot slot = new TimeSlot();
    slot.setDay(day);
    slot.setStartTime(LocalTime.of(startHour, startMin));
    slot.setEndTime(LocalTime.of(endHour, endMin));
    return slot;
  }

  /** M2: two open candidates are both returned. */
  @Test
  void findCompatibleStudyGroups() {
    // Arrange
    Preference preference = new Preference();
    preference.setCourse("COMS4156");
    preference.setMeetingMode("in-person");
    preference.setPreferredGroupSize(4);
    preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
    preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
    student.setPreference(preference);

    List<StudyGroup> candidates = new ArrayList<>(List.of(studyGroup, studyGroup3));
    when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
            .thenReturn(candidates);

    // Act
    List<StudyGroup> result = matchingService.findCompatibleStudyGroups(student);

    // Assert
    assertThat(result).containsExactlyInAnyOrder(studyGroup, studyGroup3);
  }

  /** M1: no candidate matches the basic criteria -> empty list. */
  @Test
  void findCompatibleStudyGroupsWithDoesNotMatchBasicCriteria() {
    // Arrange
    Preference preference = new Preference();
    preference.setCourse("COMS4156");
    preference.setMeetingMode("in-person");
    student.setPreference(preference);

    when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
            .thenReturn(new ArrayList<>());

    // Act
    List<StudyGroup> result = matchingService.findCompatibleStudyGroups(student);

    // Assert
    assertThat(result).isEmpty();
  }

  @Test
  void getScores() {
    // Arrange - student preference
    Preference preference = new Preference();
    preference.setCourse("COMS4156");
    preference.setMeetingMode("in-person");
    preference.setPreferredGroupSize(4);
    preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
    preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
    student.setPreference(preference);

    // Group 1
    // size: 25
    // style: 25
    // time: 30
    // total: 80
    StudyGroup group1 = new StudyGroup();
    group1.setGroupId(11L);
    group1.setName("ASE Warriors");
    group1.setSchool("Columbia");
    group1.setCourse("COMS4156");
    group1.setMemberIds(new ArrayList<>(List.of("student1")));
    group1.setMaxMembers(4);
    group1.setNumMembers(1);
    group1.setSchedules(new ArrayList<>(List.of(timeSlot, timeSlot2)));
    group1.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
    group1.setMeetingMode("in-person");
    group1.setRecruiting(true);

    // Group 2
    // size: 20
    // style: 20
    // time: 30
    // total: 70
    StudyGroup group2 = new StudyGroup();
    group2.setGroupId(12L);
    group2.setName("Spring Boot Squad");
    group2.setSchool("Columbia");
    group2.setCourse("COMS4156");
    group2.setMemberIds(new ArrayList<>(List.of("student2")));
    group2.setMaxMembers(5);
    group2.setNumMembers(1);

    TimeSlot group2Time = new TimeSlot();
    group2Time.setDay(DayOfWeek.MONDAY);
    group2Time.setStartTime(LocalTime.of(14, 0));
    group2Time.setEndTime(LocalTime.of(16, 0));

    group2.setSchedules(new ArrayList<>(List.of(group2Time)));
    group2.setStudyStyles(new ArrayList<>(List.of("focused", "independent")));
    group2.setMeetingMode("in-person");
    group2.setRecruiting(true);

    // Group 3
    // size: 25
    // style: 25
    // time: 25
    // total: 75
    StudyGroup group3 = new StudyGroup();
    group3.setGroupId(13L);
    group3.setName("Mockito Masters");
    group3.setSchool("Columbia");
    group3.setCourse("COMS4156");
    group3.setMemberIds(new ArrayList<>(List.of("student3")));
    group3.setMaxMembers(4);
    group3.setNumMembers(1);

    TimeSlot group3Time = new TimeSlot();
    group3Time.setDay(DayOfWeek.MONDAY);
    group3Time.setStartTime(LocalTime.of(15, 0));
    group3Time.setEndTime(LocalTime.of(16, 0));

    group3.setSchedules(new ArrayList<>(List.of(group3Time)));
    group3.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
    group3.setMeetingMode("in-person");
    group3.setRecruiting(true);

    // Group 4
    // size: 0
    // style: 20
    // time: 15
    // total: 35
    StudyGroup group4 = new StudyGroup();
    group4.setGroupId(14L);
    group4.setName("REST Rangers");
    group4.setSchool("Columbia");
    group4.setCourse("COMS4156");
    group4.setMemberIds(new ArrayList<>(List.of("student4")));
    group4.setMaxMembers(8);
    group4.setNumMembers(1);

    TimeSlot group4Time = new TimeSlot();
    group4Time.setDay(DayOfWeek.THURSDAY);
    group4Time.setStartTime(LocalTime.of(20, 0));
    group4Time.setEndTime(LocalTime.of(20, 30));

    group4.setSchedules(new ArrayList<>(List.of(group4Time)));
    group4.setStudyStyles(new ArrayList<>(List.of("focused", "independent")));
    group4.setMeetingMode("in-person");
    group4.setRecruiting(true);

    // Group 5
    // size: 25
    // style: 0
    // time: 0
    // total: 25
    StudyGroup group5 = new StudyGroup();
    group5.setGroupId(15L);
    group5.setName("Java Giants");
    group5.setSchool("Columbia");
    group5.setCourse("COMS4156");
    group5.setMemberIds(new ArrayList<>(List.of("student5")));
    group5.setMaxMembers(4);
    group5.setNumMembers(1);

    TimeSlot group5Time = new TimeSlot();
    group5Time.setDay(DayOfWeek.TUESDAY);
    group5Time.setStartTime(LocalTime.of(10, 0));
    group5Time.setEndTime(LocalTime.of(12, 0));

    group5.setSchedules(new ArrayList<>(List.of(group5Time)));
    group5.setStudyStyles(new ArrayList<>(List.of("independent", "quiet")));
    group5.setMeetingMode("in-person");
    group5.setRecruiting(true);

    List<StudyGroup> candidates = new ArrayList<>();
    candidates.add(group1);
    candidates.add(group2);
    candidates.add(group3);
    candidates.add(group4);
    candidates.add(group5);

    when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
            .thenReturn(candidates);

    // Act
    List<StudyGroup> result = matchingService.findCompatibleStudyGroups(student);

    // Assert
    assertThat(result.size()).isEqualTo(3);

    assertThat(result.get(0).getName()).isEqualTo("ASE Warriors");

    assertThat(result.get(1).getName()).isEqualTo("Mockito Masters");

    assertThat(result.get(2).getName()).isEqualTo("Spring Boot Squad");
  }

  /**
   * Equivalent partition testing for findCompatibleStudyGroups().
   */
  @Nested
  class FindCompatibleStudyGroupsEquivalencePartition {

    /**
     * Equivalent Partitioning.
     *
     * <pre>
     *  partition     condition                                 boundary (test cases will use)
     *  c1. INVALID   Match result < 0                          Match result != -1
     *  c2. VALID     Match result = 0                          Match result == 0
     *  c3. VALID     Match result >= 1 && Match result <= 3    Match result == 1 and == 3
     *  c4. INVALID   Match result > 3                          Match result != 4
     * </pre>
     */

    @Test
    void findCompatibleStudyGroupsWithZeroMatch() {
      // Arrange
      // c2: no candidates -> empty result
      Preference preference = new Preference();
      preference.setCourse("COMS4156");
      preference.setMeetingMode("in-person");
      preference.setPreferredGroupSize(4);
      preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
      preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
      student.setPreference(preference);

      when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
              .thenReturn(new ArrayList<>());

      // Act
      List<StudyGroup> res = matchingService.findCompatibleStudyGroups(student);

      // Assert (Covers c1 and c2)
      assertThat(res.size()).isNotEqualTo(-1);
      assertThat(res.size()).isEqualTo(0);
    }

    @Test
    void findCompatibleStudyGroupsWithOneMatch() {
      // Arrange
      // c3 lower boundary: exactly 1 candidate -> 1 match
      Preference preference = new Preference();
      preference.setCourse("COMS4156");
      preference.setMeetingMode("in-person");
      preference.setPreferredGroupSize(4);
      preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
      preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
      student.setPreference(preference);

      List<StudyGroup> candidates = new ArrayList<>();
      candidates.add(studyGroup);                      // 2/4 members, not full
      when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
              .thenReturn(candidates);

      // Act
      List<StudyGroup> res = matchingService.findCompatibleStudyGroups(student);


      // Assert (Covers half of c3)
      assertThat(res.size()).isEqualTo(1);
    }

    @Test
    void findCompatibleStudyGroupsWithThreeMatches() {
      // Arrange
      // c3 upper boundary: exactly 3 candidates -> 3 matches (= MAX_MATCH_RESULT)
      Preference preference = new Preference();
      preference.setCourse("COMS4156");
      preference.setMeetingMode("in-person");
      preference.setPreferredGroupSize(4);
      preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
      preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
      student.setPreference(preference);

      // setUp() never sets studyGroup3's schedules and styles; scoring would throw a
      // NullPointerException on them, so set them here
      studyGroup3.setSchedules(new ArrayList<>(List.of(timeSlot)));
      studyGroup3.setStudyStyles(new ArrayList<>(List.of("focused")));

      List<StudyGroup> candidates = new ArrayList<>();
      candidates.add(studyGroup);                      // 2/4 members
      candidates.add(studyGroup2);                     // 1/3 members
      candidates.add(studyGroup3);                     // 2/10 members (memberIds list)
      when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
              .thenReturn(candidates);

      // Act
      List<StudyGroup> res = matchingService.findCompatibleStudyGroups(student);

      // Assert (covers rest half of c3)
      assertThat(res.size()).isEqualTo(3);
    }

    @Test
    void findCompatibleStudyGroupsWithMoreThanThreeMatches() {
      // Arrange
      // c3 upper boundary: exactly 3 candidates -> 3 matches (= MAX_MATCH_RESULT)
      Preference preference = new Preference();
      preference.setCourse("COMS4156");
      preference.setMeetingMode("in-person");
      preference.setPreferredGroupSize(4);
      preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
      preference.setAvailableTimes(new ArrayList<>(List.of(timeSlot, timeSlot2)));
      student.setPreference(preference);

      StudyGroup studyGroup4 = new StudyGroup();
      studyGroup4.setGroupId(4L);
      studyGroup4.setName("Extra Group");
      studyGroup4.setSchool("Columbia");
      studyGroup4.setCourse("COMS4156");
      studyGroup4.setMemberIds(new ArrayList<>(List.of("someone")));
      studyGroup4.setMaxMembers(4);
      studyGroup4.setNumMembers(1);
      studyGroup4.setSchedules(new ArrayList<>(List.of(timeSlot2)));
      studyGroup4.setStudyStyles(new ArrayList<>(List.of("collaborative")));
      studyGroup4.setMeetingMode("in-person");
      studyGroup4.setRecruiting(true);

      // setUp() never sets studyGroup3's schedules and styles; scoring would throw a
      // NullPointerException on them, so set them here
      studyGroup3.setSchedules(new ArrayList<>(List.of(timeSlot)));
      studyGroup3.setStudyStyles(new ArrayList<>(List.of("focused")));

      List<StudyGroup> candidates = new ArrayList<>();
      candidates.add(studyGroup);                      // 2/4 members
      candidates.add(studyGroup2);                     // 1/3 members
      candidates.add(studyGroup3);                     // 2/10 members (memberIds list)
      candidates.add(studyGroup3);                     // 2/10 members (memberIds list)
      candidates.add(studyGroup4);
      when(studyGroupService.getCandidateGroups("Columbia", "COMS4156", "in-person"))
              .thenReturn(candidates);

      // Act
      List<StudyGroup> res = matchingService.findCompatibleStudyGroups(student);

      // Assert (covers c4)
      assertThat(res.size()).isEqualTo(3);
      assertThat(res.size()).isNotEqualTo(4);

    }

  }


  /**
   * Equivalent partition testing for getScores().
   */
  @Nested
  class GetScoresEquivalentPartition {

    /**
     * Equivalent Partitioning.
     *
     * <pre>
     *  c1. False                     c2. True                     c3. True
     *
     *  currMember < maxMember       currMember == maxMember       currMember > maxMember
     *
     *  Boundary Analysis (test cases will use):
     *
     *  just below 1                 matches                       just above 1
     *  0 < 1                        1 == 1                        2 >= 1
     *
     *  Invalid partition (MF-4): capacity 0 is treated as full, so the group is never offered.
     *  MF-4 AI-generated (Claude Code), reviewed by Hyunwoo Kang.
     * </pre>
     */
    @Nested
    class IsAlreadyFulled {
      @ParameterizedTest
      @CsvSource({
          "0, 1, false",
          "1, 1, true",
          "2, 1, true",
          "0, 0, true"
      })
      void boundaries(int currMembers, int maxMembers, boolean expected) {
        assertThat(matchingService.isAlreadyFulled(currMembers, maxMembers)).isEqualTo(expected);
      }
    }

    /**
     * Equivalent Partitioning (student's preferred size = 4).
     *
     * <pre>
     *  c1. 0            c2. 20           c3. 25           c4. 20           c5. 0
     *
     *  max <= pref-2    max == pref-1    max == pref      max == pref+1    max >= pref+2
     *
     *  Boundary Analysis (test cases will use):
     *
     *  2                3                4                5                6
     *
     *  Invalid partitions (MS-6, MS-7): a preferred size or group maximum that is not positive
     *  earns 0. Boundaries: 0 and -1 are invalid, 1 is the smallest valid size.
     *  MS-6/MS-7 AI-generated (Claude Code), reviewed by Hyunwoo Kang.
     * </pre>
     */
    @Nested
    class GetSizeScore {
      @ParameterizedTest
      @CsvSource({
          "4, 2, 0",
          "4, 3, 20",
          "4, 4, 25",
          "4, 5, 20",
          "4, 6, 0",
          "1, 1, 25",
          "0, 1, 0",
          "-1, 0, 0",
          "1, 0, 0",
          "4, -1, 0"
      })
      void boundaries(int prefSize, int groupMaxMember, int expected) {
        assertThat(matchingService.getSizeScore(prefSize, groupMaxMember)).isEqualTo(expected);
      }
    }

    /**
     * Equivalent Partitioning (student's preferred styles = [collaborative, focused]).
     *
     * <pre>
     *  c1. 25                        c2. 20                        c3. 0
     *
     *  all styles shared             at least one shared           none shared
     *
     *  Test cases will use:
     *
     *  [collaborative, focused,      [focused]                     [independent]
     *   independent]
     * </pre>
     */
    @Nested
    class GetStyleScore {
      private final List<String> prefStyles = List.of("collaborative", "focused");

      @Test
      void allShared() {
        List<String> groupStyles = List.of("collaborative", "focused", "independent");
        assertThat(matchingService.getStyleScore(prefStyles, groupStyles)).isEqualTo(25);
      }

      @Test
      void someShared() {
        List<String> groupStyles = List.of("focused");
        assertThat(matchingService.getStyleScore(prefStyles, groupStyles)).isEqualTo(20);
      }

      @Test
      void noneShared() {
        List<String> groupStyles = List.of("independent");
        assertThat(matchingService.getStyleScore(prefStyles, groupStyles)).isEqualTo(0);
      }

      /**
       * MY-4 (invalid): a student with no preferred style used to score 25 against every group,
       * because 0 shared == 0 preferred. AI-generated (Claude Code), reviewed by Hyunwoo Kang.
       */
      @Test
      void emptyStudentStylesScoreZero() {
        List<String> groupStyles = List.of("collaborative", "focused");
        assertThat(matchingService.getStyleScore(List.of(), groupStyles)).isEqualTo(0);
      }

      /** MY-5 (invalid): null lists on either side score 0 instead of throwing. AI-generated
       * (Claude Code), reviewed by Hyunwoo Kang.
       */
      @Test
      void nullStylesScoreZero() {
        assertThat(matchingService.getStyleScore(null, List.of("focused"))).isEqualTo(0);
        assertThat(matchingService.getStyleScore(prefStyles, null)).isEqualTo(0);
      }

      /** MY-6: a group with no styles shares nothing. AI-generated (Claude Code), reviewed by
       * Hyunwoo Kang.
       */
      @Test
      void emptyGroupStylesScoreZero() {
        assertThat(matchingService.getStyleScore(prefStyles, List.of())).isEqualTo(0);
      }
    }

    /**
     * Equivalent Partitioning (student slot = Monday 14:00-16:00).
     *
     * <pre>
     *  c1. 0              c2. 0               c3. partial        c4. contained      c5. summed
     *
     *  different day      same day, touching  partly overlaps    one inside other   several slots
     *
     *  Test cases will use:
     *
     *  Tue 14:00-16:00    Mon 16:00-18:00     Mon 15:00-17:00    Mon 14:30-15:30    Mon + Thu
     *  -> 0               -> 0                -> 60              -> 60              -> 120
     * </pre>
     */
    @Nested
    class GetOverlapMinutes {

      @Test
      void differentDay() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.TUESDAY, 14, 0, 16, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(0);
      }

      @Test
      void sameDayTouching() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.MONDAY, 16, 0, 18, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(0);
      }

      @Test
      void partialOverlap() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.MONDAY, 15, 0, 17, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(60);
      }

      @Test
      void containedOverlap() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.MONDAY, 14, 30, 15, 30));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(60);
      }

      @Test
      void severalSlotsSummed() {
        List<TimeSlot> pref =
            List.of(
                slot(DayOfWeek.MONDAY, 14, 0, 15, 0), slot(DayOfWeek.THURSDAY, 18, 0, 19, 0));
        List<TimeSlot> group =
            List.of(
                slot(DayOfWeek.MONDAY, 14, 0, 15, 0), slot(DayOfWeek.THURSDAY, 18, 0, 19, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(120);
      }

      /** MO-6: one side has no slots. AI-generated (Claude Code), reviewed by Hyunwoo Kang. */
      @Test
      void emptySlotListsOverlapZero() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        assertThat(matchingService.getOverlapMinutes(pref, List.of())).isEqualTo(0);
        assertThat(matchingService.getOverlapMinutes(List.of(), pref)).isEqualTo(0);
      }

      /** MO-7 (invalid): null slot lists count as no slots. AI-generated (Claude Code), reviewed
       * by Hyunwoo Kang.
       */
      @Test
      void nullSlotListsOverlapZero() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        assertThat(matchingService.getOverlapMinutes(null, pref)).isEqualTo(0);
        assertThat(matchingService.getOverlapMinutes(pref, null)).isEqualTo(0);
      }

      /** MO-8 (invalid): a slot that ends before it starts adds no minutes. AI-generated (Claude
       * Code), reviewed by Hyunwoo Kang.
       */
      @Test
      void invertedSlotOverlapsZero() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.MONDAY, 16, 0, 14, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(0);
      }

      /**
       * MO-10 (invalid, SA-03): a slot with a missing day or time is skipped instead of throwing,
       * and the remaining valid slots still count. AI-generated (Claude Code), reviewed by Hyunwoo
       * Kang.
       */
      @Test
      void incompleteSlotsAreSkipped() {
        TimeSlot noStart = slot(DayOfWeek.MONDAY, 14, 0, 16, 0);
        noStart.setStartTime(null);
        TimeSlot noDay = slot(DayOfWeek.MONDAY, 14, 0, 16, 0);
        noDay.setDay(null);
        List<TimeSlot> pref =
            java.util.Arrays.asList(noStart, null, slot(DayOfWeek.MONDAY, 14, 0, 15, 0));
        List<TimeSlot> group = List.of(noDay, slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(60);
      }

      /** MO-9 (boundary): a one-minute overlap is the smallest positive result. AI-generated
       * (Claude Code), reviewed by Hyunwoo Kang.
       */
      @Test
      void oneMinuteOverlap() {
        List<TimeSlot> pref = List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0));
        List<TimeSlot> group = List.of(slot(DayOfWeek.MONDAY, 15, 59, 17, 0));
        assertThat(matchingService.getOverlapMinutes(pref, group)).isEqualTo(1);
      }
    }

    /**
     * Equivalent Partitioning.
     *
     * <pre>
     *  c1. 0              c2. 15               c3. 25                c4. 30
     *
     *  no overlap         0 < minutes < 60     60 <= minutes < 120   minutes >= 120
     *
     *  Boundary Analysis (test cases will use):
     *
     *  0                  1, 59                60, 61, 119           120, 121
     *
     *  Invalid partition (MT-5): negative minutes score 0 (boundary -1).
     *  MT-5 AI-generated (Claude Code), reviewed by Hyunwoo Kang.
     * </pre>
     */
    @Nested
    class GetTimeScore {
      @ParameterizedTest
      @CsvSource({
          "0, 0",
          "1, 15",
          "59, 15",
          "60, 25",
          "61, 25",
          "119, 25",
          "120, 30",
          "121, 30",
          "-1, 0"
      })
      void boundaries(long overlapMinutes, int expected) {
        assertThat(matchingService.getTimeScore(overlapMinutes)).isEqualTo(expected);
      }
    }

    /**
     * Equivalent Partitioning.
     *
     * <pre>
     *  c1. excluded                          c2. included with total score
     *
     *  group is already full                 group has open seats
     *
     *  Test cases will use:
     *
     *  max 2, members 2                      max 4, members 1, same styles, same 2-hour slot
     *  -> not in the map                     -> 25 + 25 + 30 = 80
     * </pre>
     */
    @Nested
    class GetScores {

      @Test
      void fullGroupExcludedAndOpenGroupScored() {
        Preference preference = new Preference();
        preference.setPreferredGroupSize(4);
        preference.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
        preference.setAvailableTimes(
                new ArrayList<>(List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0))));
        student.setPreference(preference);

        StudyGroup openGroup = new StudyGroup();
        openGroup.setGroupId(10L);
        openGroup.setMemberIds(new ArrayList<>(List.of("someone")));
        openGroup.setMaxMembers(4);
        openGroup.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
        openGroup.setSchedules(new ArrayList<>(List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0))));

        StudyGroup fullGroup = new StudyGroup();
        fullGroup.setGroupId(11L);
        fullGroup.setMemberIds(new ArrayList<>(List.of("a", "b")));
        fullGroup.setMaxMembers(2);
        fullGroup.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
        fullGroup.setSchedules(new ArrayList<>(List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0))));

        Map<StudyGroup, Integer> scores =
                matchingService.getScores(student, List.of(openGroup, fullGroup));

        assertThat(scores).containsOnlyKeys(openGroup);
        assertThat(scores.get(openGroup)).isEqualTo(80);
      }

      /** MG-3: no candidates gives an empty score map. AI-generated (Claude Code), reviewed by
       * Hyunwoo Kang.
       */
      @Test
      void noCandidatesGivesEmptyMap() {
        Preference preference = new Preference();
        preference.setPreferredGroupSize(4);
        preference.setStudyStyles(new ArrayList<>(List.of("focused")));
        preference.setAvailableTimes(new ArrayList<>());
        student.setPreference(preference);

        assertThat(matchingService.getScores(student, List.of())).isEmpty();
      }

      /**
       * MG-4 (invalid): a student with no styles and no times is scored on size only, so an empty
       * preference cannot outrank a real match. AI-generated (Claude Code), reviewed by Hyunwoo
       * Kang.
       */
      @Test
      void emptyPreferenceIsScoredOnSizeOnly() {
        Preference preference = new Preference();
        preference.setPreferredGroupSize(4);
        preference.setStudyStyles(new ArrayList<>());
        preference.setAvailableTimes(new ArrayList<>());
        student.setPreference(preference);

        StudyGroup group = new StudyGroup();
        group.setGroupId(12L);
        group.setMemberIds(new ArrayList<>(List.of("someone")));
        group.setMaxMembers(4);
        group.setStudyStyles(new ArrayList<>(List.of("collaborative", "focused")));
        group.setSchedules(new ArrayList<>(List.of(slot(DayOfWeek.MONDAY, 14, 0, 16, 0))));

        assertThat(matchingService.getScores(student, List.of(group)).get(group)).isEqualTo(25);
      }
    }
  }
}