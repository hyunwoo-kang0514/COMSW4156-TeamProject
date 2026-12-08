package com.studymate.repository;

import com.studymate.domain.StudyGroup;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** JPA repository for {@link StudyGroup} records and matching candidate queries. */
public interface StudyGroupRepository extends JpaRepository<StudyGroup, Long> {

  @Query(
      """
    SELECT g
    FROM StudyGroup g
    WHERE g.school = :school
      AND g.course = :course
      AND g.meetingMode = :meetingMode
      AND g.isRecruiting = true
      """)
  List<StudyGroup> findCandidateGroups(
      @Param("school") String school,
      @Param("course") String course,
      @Param("meetingMode") String meetingMode);

  /**
   * Atomically takes one seat in a group if it is still recruiting and not full.
   *
   * <p>The check and the increment run as one UPDATE, so the database row lock serializes
   * concurrent joins and two clients can never both take the last seat. The persistence context is
   * cleared afterwards so the next read sees the new count. AI-generated (Claude Code), reviewed by
   * Hyunwoo Kang. See README "AI Documentation".
   *
   * @param groupId the group to take a seat in
   * @return 1 if a seat was taken, 0 if the group is full, closed or missing
   */
  @Modifying(flushAutomatically = true, clearAutomatically = true)
  @Query(
      """
    UPDATE StudyGroup g
    SET g.numMembers = g.numMembers + 1
    WHERE g.groupId = :groupId
      AND g.numMembers < g.maxMembers
      AND g.isRecruiting = true
      """)
  int reserveSeat(@Param("groupId") Long groupId);
}
