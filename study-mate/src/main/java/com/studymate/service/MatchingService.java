package com.studymate.service;

import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.domain.TimeSlot;
import java.time.Duration;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Service;

/** Scores and ranks study groups that are compatible with a student's preference. */
@Service
public class MatchingService {

  private static final int MAX_MATCH_RESULT = 3;
  private final StudyGroupService studyGroupService;

  public MatchingService(final StudyGroupService studyGroupService) {
    this.studyGroupService = studyGroupService;
  }

  /**
   * Find compatible study groups.
   *
   * @param student instance of the student
   * @return list of group that match (max = MAX_MATCH_RESULT)
   */
  public List<StudyGroup> findCompatibleStudyGroups(Student student) {
    // Get study groups that meet basic criteria: still recruiting, match school, match course,
    // match mode
    List<StudyGroup> candidates =
            studyGroupService.getCandidateGroups(
                    student.getSchool(),
                    student.getPreference().getCourse(),
                    student.getPreference().getMeetingMode());

    // if there is no study groups that match basic criteria, just return
    if (candidates.isEmpty()) {
      return candidates;
    }
    return getMatchResult(getScores(student, candidates));
  }

  /**
   * Scores each candidate group against the student's preference.
   *
   * <p>Groups that are already full are skipped. Each remaining group gets a size score, a
   * study-style score and a time-overlap score, for a maximum of 80 points.
   *
   * @param student the student whose preference is used for scoring
   * @param candidates groups that already match school, course and meeting mode
   * @return a map from each non-full candidate group to its total score
   */
  Map<StudyGroup, Integer> getScores(Student student, List<StudyGroup> candidates) {
    List<TimeSlot> prefTimes = student.getPreference().getAvailableTimes();
    List<String> prefStyles = student.getPreference().getStudyStyles();
    int prefSize = student.getPreference().getPreferredGroupSize();
    Map<StudyGroup, Integer> scores = new HashMap<>();

    for (StudyGroup group : candidates) {
      // Skip groups that are already full
      if (isAlreadyFulled(group.getMemberIds().size(), group.getMaxMembers())) {
        continue;
      }
      int score = 0;
      score += getSizeScore(prefSize, group.getMaxMembers());
      score += getStyleScore(prefStyles, group.getStudyStyles());
      score += getTimeScore(getOverlapMinutes(prefTimes, group.getSchedules()));

      scores.put(group, score);
    }
    return scores;
  }

  /**
   * Checks whether a group has no open seats left.
   *
   * @param currMemberNum current number of members in the group
   * @param maxMemberNum maximum number of members the group accepts
   * @return true if the group is full, false otherwise
   */
  boolean isAlreadyFulled(int currMemberNum, int maxMemberNum) {
    // Fix bugs: currMember should be greater than equal to max member considering DB
    return currMemberNum >= maxMemberNum;
  }

  /**
   * Scores how close the group's capacity is to the student's preferred group size.
   *
   * <p>A non-positive size on either side is invalid data and earns no points. Input guard
   * AI-generated (Claude Code), reviewed by Hyunwoo Kang. See README "AI Documentation".
   *
   * @param studentPrefSize the student's preferred group size
   * @param groupMaxMember the group's maximum number of members
   * @return 25 if they are equal, 20 if they differ by one, 0 otherwise or if either is not
   *     positive
   */
  int getSizeScore(int studentPrefSize, int groupMaxMember) {
    if (studentPrefSize <= 0 || groupMaxMember <= 0) {
      return 0;
    }
    if (studentPrefSize == groupMaxMember) {
      return 25;
    }
    if (Math.abs(studentPrefSize - groupMaxMember) == 1) {
      return 20;
    }
    return 0;
  }

  /**
   * Scores how many of the student's preferred study styles the group shares.
   *
   * <p>Study styles are assumed to be unique within each list. A student with no preferred style
   * (null or empty) earns no style points; before this guard the empty list counted as "all
   * shared" and scored 25 against every group. Guard AI-fixed (Claude Code), reviewed by Hyunwoo
   * Kang. See README "AI Documentation".
   *
   * @param studentPrefStyles the student's preferred study styles
   * @param groupPrefStyles the group's study styles
   * @return 25 if all of the student's styles are shared, 20 if at least one is, 0 otherwise
   */
  int getStyleScore(List<String> studentPrefStyles, List<String> groupPrefStyles) {
    if (studentPrefStyles == null
        || studentPrefStyles.isEmpty()
        || groupPrefStyles == null
        || groupPrefStyles.isEmpty()) {
      return 0;
    }
    long shared = studentPrefStyles.stream().filter(groupPrefStyles::contains).count();
    if (shared == studentPrefStyles.size()) {
      return 25;
    }
    return shared >= 1 ? 20 : 0;
  }

  /**
   * Computes the total weekly minutes in which two sets of time slots overlap.
   *
   * <p>Slots on different days never overlap, and slots that only touch (one ends when the other
   * starts) count as zero minutes. A null list is treated as having no slots, and a slot with a
   * missing day, start or end time is skipped (static analysis finding SA-03: preferences store
   * slots as sent, so such a slot used to make matching throw). Null guards AI-generated (Claude
   * Code), reviewed by Hyunwoo Kang. See README "AI Documentation".
   *
   * @param studentPreferredStudyTimes the student's available time slots
   * @param groupStudyTimes the group's scheduled time slots
   * @return the total number of overlapping minutes
   */
  long getOverlapMinutes(
          List<TimeSlot> studentPreferredStudyTimes, List<TimeSlot> groupStudyTimes) {
    if (studentPreferredStudyTimes == null || groupStudyTimes == null) {
      return 0;
    }
    long total = 0;
    for (TimeSlot p : studentPreferredStudyTimes) {
      if (!isComplete(p)) {
        continue;
      }
      for (TimeSlot g : groupStudyTimes) {
        if (!isComplete(g) || p.getDay() != g.getDay()) {
          continue;
        }
        // Later start time and earlier end time
        LocalTime start =
                p.getStartTime().isAfter(g.getStartTime()) ? p.getStartTime() : g.getStartTime();
        LocalTime end =
                p.getEndTime().isBefore(g.getEndTime()) ? p.getEndTime() : g.getEndTime();
        if (start.isBefore(end)) {
          total += Duration.between(start, end).toMinutes();
        }
      }
    }
    return total;
  }

  /**
   * Checks that a time slot has a day, a start time and an end time.
   *
   * @param slot the slot to check
   * @return true if the slot and all three fields are present
   */
  private boolean isComplete(TimeSlot slot) {
    return slot != null
        && slot.getDay() != null
        && slot.getStartTime() != null
        && slot.getEndTime() != null;
  }

  /**
   * Scores the amount of weekly time overlap between the student and the group.
   *
   * @param overlapMinutes total overlapping minutes per week
   * @return 30 if at least 120, 25 if at least 60, 15 if more than 0, 0 otherwise
   */
  int getTimeScore(long overlapMinutes) {
    if (overlapMinutes >= 120) {
      return 30;
    }
    if (overlapMinutes >= 60) {
      return 25;
    }
    if (overlapMinutes > 0) {
      return 15;
    }
    return 0;
  }

  /**
   * Get match result.
   *
   * @param scores scores of associated study group
   * @return list of match result
   */
  private List<StudyGroup> getMatchResult(Map<StudyGroup, Integer> scores) {
    List<Map.Entry<StudyGroup, Integer>> rankedGroups = new ArrayList<>(scores.entrySet());
    rankedGroups.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
    List<StudyGroup> matchResult = new ArrayList<>();
    for (int i = 0; i < rankedGroups.size() && i < MAX_MATCH_RESULT; i++) {
      matchResult.add(rankedGroups.get(i).getKey());
    }
    return matchResult;
  }
}