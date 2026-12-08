package com.studymate.service;

import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.domain.TimeSlot;
import com.studymate.repository.StudyGroupRepository;
import com.studymate.request.CreateStudyGroupRequest;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Creates study groups and manages their membership (join and leave). */
@Service
public class StudyGroupService {

  private final StudyGroupRepository studyGroupRepository;
  private final StudentService studentService;

  @Autowired
  public StudyGroupService(
      StudyGroupRepository studyGroupRepository, StudentService studentService) {
    this.studyGroupRepository = studyGroupRepository;
    this.studentService = studentService;
  }

  /**
   * Creates and saves a recruiting study group with the creator as its first member.
   *
   * <p>AI-generated with OpenAI Codex.
   *
   * @param request the caller-provided group details and creator's numeric database ID
   * @return the saved group, including its generated group ID
   * @throws IllegalArgumentException if required information or group values are invalid
   * @throws NoSuchElementException if the creator does not exist
   */
  @Transactional
  public StudyGroup createStudyGroup(CreateStudyGroupRequest request) {
    if (request == null
        || request.getCreatorStudentId() == null
        || request.getCreatorStudentId() <= 0) {
      throw new IllegalArgumentException("A positive creatorStudentId is required.");
    }

    Student creator = studentService.findStudentById(request.getCreatorStudentId());
    if (creator == null) {
      throw new NoSuchElementException("Student not found for ID " + request.getCreatorStudentId());
    }

    requireText(creator.getSchool(), "Creator school");
    requireText(creator.getStudentId(), "Creator student identifier");
    if (request.getMaxMembers() == null || request.getMaxMembers() < 2) {
      throw new IllegalArgumentException("maxMembers must be at least 2.");
    }
    String meetingMode = requireText(request.getMeetingMode(), "meetingMode");
    if (!Set.of("IN_PERSON", "ONLINE", "HYBRID").contains(meetingMode)) {
      throw new IllegalArgumentException("meetingMode must be IN_PERSON, ONLINE, or HYBRID.");
    }

    StudyGroup group = new StudyGroup();
    group.setName(requireText(request.getName(), "name"));
    group.setCourse(requireText(request.getCourse(), "course"));
    group.setSchool(creator.getSchool());
    group.setMaxMembers(request.getMaxMembers());
    group.setSchedules(copyValidSchedules(request.getSchedules()));
    group.setStudyStyles(copyValidStudyStyles(request.getStudyStyles()));
    group.setMeetingMode(meetingMode);
    group.setMemberIds(new ArrayList<>(List.of(creator.getStudentId())));
    group.setNumMembers(group.getMemberIds().size());
    group.setRecruiting(true);
    return studyGroupRepository.save(group);
  }

  /**
   * Validates weekly time slots and copies them without retaining mutable request objects.
   *
   * <p>AI-generated with OpenAI Codex.
   *
   * @param schedules the requested weekly meeting times
   * @return independent, valid time slots
   * @throws IllegalArgumentException if times are missing, reversed, duplicated, or overlapping
   */
  private List<TimeSlot> copyValidSchedules(List<TimeSlot> schedules) {
    if (schedules == null || schedules.isEmpty()) {
      throw new IllegalArgumentException("At least one schedule is required.");
    }
    List<TimeSlot> copies = new ArrayList<>();
    for (TimeSlot schedule : schedules) {
      if (schedule == null
          || schedule.getDay() == null
          || schedule.getStartTime() == null
          || schedule.getEndTime() == null
          || !schedule.getStartTime().isBefore(schedule.getEndTime())) {
        throw new IllegalArgumentException(
            "Each schedule requires a day and a start time before its end time.");
      }
      for (TimeSlot existing : copies) {
        if (existing.getDay() == schedule.getDay()
            && schedule.getStartTime().isBefore(existing.getEndTime())
            && existing.getStartTime().isBefore(schedule.getEndTime())) {
          throw new IllegalArgumentException("Schedules on the same day must not overlap.");
        }
      }
      TimeSlot copy = new TimeSlot();
      copy.setDay(schedule.getDay());
      copy.setStartTime(schedule.getStartTime());
      copy.setEndTime(schedule.getEndTime());
      copies.add(copy);
    }
    return copies;
  }

  /**
   * Validates study styles and copies their trimmed values without imposing a fixed vocabulary.
   *
   * @param studyStyles the requested study approaches
   * @return nonblank, unique study styles
   * @throws IllegalArgumentException if styles are missing, blank, or duplicated
   */
  private List<String> copyValidStudyStyles(List<String> studyStyles) {
    if (studyStyles == null || studyStyles.isEmpty()) {
      throw new IllegalArgumentException("At least one study style is required.");
    }
    List<String> copies = new ArrayList<>();
    Set<String> uniqueStyles = new HashSet<>();
    for (String style : studyStyles) {
      String trimmedStyle = requireText(style, "studyStyles entry");
      if (!uniqueStyles.add(trimmedStyle)) {
        throw new IllegalArgumentException("Study styles must not contain duplicates.");
      }
      copies.add(trimmedStyle);
    }
    return copies;
  }

  /**
   * Requires a text value and removes surrounding whitespace.
   *
   * <p>AI-generated with OpenAI Codex.
   *
   * @param value the text to validate
   * @param fieldName the field identified in a validation error
   * @return the trimmed text
   * @throws IllegalArgumentException if the value is null or blank
   */
  private String requireText(String value, String fieldName) {
    if (value == null || value.isBlank()) {
      throw new IllegalArgumentException(fieldName + " is required and must not be blank.");
    }
    return value.trim();
  }

  /**
   * Get all groups that exist in the database.
   *
   * @return all groups that exist
   */
  public List<StudyGroup> getAllStudyGroups() {
    return studyGroupRepository.findAll();
  }

  /** Get all recruiting groups with the given school, course, and meeting mode. */
  public List<StudyGroup> getCandidateGroups(String school, String course, String mode) {
    return studyGroupRepository.findCandidateGroups(school, course, mode);
  }

  /**
   * Find study group by id.
   *
   * @param groupId id of the study group
   * @return corresponding StudyGroup object, or null if it does not exist
   */
  public StudyGroup findStudyGroupById(Long groupId) {
    return studyGroupRepository.findById(groupId).orElse(null);
  }

  /**
   * Check whether a student is in the group.
   *
   * @param student instance of student
   * @param studyGroup instance of study group
   * @return True if already member, false otherwise
   */
  public boolean isMember(Student student, StudyGroup studyGroup) {
    String studentId = student.getStudentId();
    List<String> members = studyGroup.getMemberIds();

    for (String member : members) {
      if (member.equals(studentId)) {
        return true;
      }
    }
    return false;
  }

  /**
   * Check availability of the group.
   *
   * @param studyGroup instance of the study group
   * @return True if can join, false otherwise
   */
  public boolean canJoin(StudyGroup studyGroup) {
    return studyGroup.getNumMembers() < studyGroup.getMaxMembers() && studyGroup.isRecruiting();
  }

  /**
   * Join a student to a group.
   *
   * <p>Adds the member to the given object and saves it. This does not guard against concurrent
   * joins; the join endpoint uses {@link #joinGroupAtomically} instead.
   *
   * @param student instance of the student
   * @param studyGroup instance of study group
   * @return the saved group with the student added
   */
  public StudyGroup joinGroup(Student student, StudyGroup studyGroup) {
    List<String> newMemberIds = studyGroup.getMemberIds();
    newMemberIds.add(student.getStudentId());
    studyGroup.setMemberIds(newMemberIds);
    studyGroup.setNumMembers(studyGroup.getNumMembers() + 1);
    return studyGroupRepository.save(studyGroup);
  }

  /**
   * Join a student to a group so that concurrent joins can never overfill it.
   *
   * <p>The seat is taken with one atomic UPDATE ({@link StudyGroupRepository#reserveSeat}) before
   * the member id is added, so when several clients race for the last seat only one succeeds. The
   * group is re-read after the seat is taken, so a concurrent join by the same student is detected
   * and the extra seat is given back. AI-generated (Claude Code), reviewed by Hyunwoo Kang. See
   * README "AI Documentation".
   *
   * @param student instance of the student
   * @param groupId id of the group to join
   * @return the saved group with the student added, or null if no seat was left (the group is
   *     full, not recruiting, or gone)
   */
  @Transactional
  public StudyGroup joinGroupAtomically(Student student, Long groupId) {
    if (studyGroupRepository.reserveSeat(groupId) == 0) {
      return null;
    }
    // reserveSeat cleared the persistence context, so this reads the committed state
    StudyGroup current = studyGroupRepository.findById(groupId).orElseThrow();
    if (isMember(student, current)) {
      // The same student joined concurrently and got in first; release the extra seat
      current.setNumMembers(current.getNumMembers() - 1);
      return studyGroupRepository.save(current);
    }
    current.getMemberIds().add(student.getStudentId());
    return studyGroupRepository.save(current);
  }

  /**
   * Remove a student from a group and persist the change. Every occurrence of the student's id is
   * removed from memberIds (guards against duplicate rows left by older data), and numMembers is
   * decremented by the number of ids removed, never going below zero. The group itself is kept even
   * if it becomes empty, and its isRecruiting flag is left unchanged. The caller is expected to
   * check isMember() first; if the student is not a member this method changes nothing and does not
   * touch the database. AI-generated (Claude Code), reviewed by Ziyue Fang. See README "AI
   * Documentation".
   *
   * @param student instance of the student leaving
   * @param studyGroup instance of the study group
   * @return the saved group reflecting the updated membership
   */
  @Transactional
  public StudyGroup leaveGroup(Student student, StudyGroup studyGroup) {
    List<String> memberIds = studyGroup.getMemberIds();
    int sizeBefore = memberIds.size();
    memberIds.removeIf(member -> member.equals(student.getStudentId()));
    int removed = sizeBefore - memberIds.size();
    if (removed == 0) {
      return studyGroup;
    }
    studyGroup.setMemberIds(memberIds);
    studyGroup.setNumMembers(Math.max(0, studyGroup.getNumMembers() - removed));
    return studyGroupRepository.save(studyGroup);
  }
}
