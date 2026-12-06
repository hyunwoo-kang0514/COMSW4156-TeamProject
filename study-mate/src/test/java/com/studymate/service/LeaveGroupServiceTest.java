package com.studymate.service;

// AI-generated (Claude Code), reviewed by Ziyue Fang. See README "AI Documentation".

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.studymate.domain.Student;
import com.studymate.domain.StudyGroup;
import com.studymate.repository.StudyGroupRepository;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

/**
 * Equivalence-partition unit tests for the leave side of {@link StudyGroupService}: {@code
 * isMember} and {@code leaveGroup}, plus a class test that runs join, membership, capacity and
 * leave together. The repository is mocked; {@code save} returns its argument. Partition IDs (LM-*,
 * LG-*, LC-*) match the table in README section 6, "Leave Study Group testing".
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class LeaveGroupServiceTest {

  private static final String LEAVER_ID = "zf2389";
  private static final String OTHER_ID = "hk3382";

  @Mock private StudyGroupRepository studyGroupRepository;
  @Mock private StudentService studentService;

  private StudyGroupService studyGroupService;
  private Student leaver;
  private Student other;

  @BeforeEach
  void setUp() {
    studyGroupService = new StudyGroupService(studyGroupRepository, studentService);
    when(studyGroupRepository.save(any(StudyGroup.class)))
        .thenAnswer(invocation -> invocation.getArgument(0));
    leaver = student(1L, LEAVER_ID);
    other = student(2L, OTHER_ID);
  }

  private static Student student(Long id, String studentId) {
    Student student = new Student();
    student.setId(id);
    student.setStudentId(studentId);
    student.setApiKey("key-" + studentId);
    return student;
  }

  /** Builds a group whose numMembers matches the member list unless told otherwise. */
  private static StudyGroup group(int maxMembers, boolean recruiting, String... memberIds) {
    StudyGroup group = new StudyGroup();
    group.setGroupId(10L);
    group.setMemberIds(new ArrayList<>(List.of(memberIds)));
    group.setNumMembers(memberIds.length);
    group.setMaxMembers(maxMembers);
    group.setRecruiting(recruiting);
    return group;
  }

  /** {@code isMember}: decides whether leave changes anything (controller idempotency check). */
  @Nested
  class IsMember {

    /** LM-1: empty member list (boundary: 0 members) -> false. */
    @Test
    void emptyGroupIsNotMember() {
      assertThat(studyGroupService.isMember(leaver, group(4, true))).isFalse();
    }

    /** LM-2: student is the only member (boundary: 1 member) -> true. */
    @Test
    void onlyMemberIsMember() {
      assertThat(studyGroupService.isMember(leaver, group(4, true, LEAVER_ID))).isTrue();
    }

    /** LM-3: student is the last of several members -> true. */
    @Test
    void lastOfSeveralIsMember() {
      assertThat(studyGroupService.isMember(leaver, group(4, true, OTHER_ID, "x1", LEAVER_ID)))
          .isTrue();
    }

    /** LM-4: other members only -> false. */
    @Test
    void otherMembersOnlyIsNotMember() {
      assertThat(studyGroupService.isMember(leaver, group(4, true, OTHER_ID, "x1"))).isFalse();
    }

    /** LM-5: an id that differs only by case or whitespace is a different student -> false. */
    @ParameterizedTest
    @ValueSource(strings = {"ZF2389", "zf2389 ", " zf2389", "zf238"})
    void nearMatchIsNotMember(String nearMatch) {
      assertThat(studyGroupService.isMember(leaver, group(4, true, nearMatch))).isFalse();
    }
  }

  /** {@code leaveGroup}: removes the student and keeps numMembers in step with memberIds. */
  @Nested
  class LeaveGroup {

    /**
     * LG-1 (valid): a member leaves. Boundaries on group size before leaving: 1 (last member, B), 2
     * (B), and 4 (a full group of max 4, B). numMembers drops by one and the group is saved once.
     */
    @ParameterizedTest(name = "{0} members before leaving")
    @ValueSource(ints = {1, 2, 4})
    void memberLeavesAtSizeBoundaries(int sizeBefore) {
      List<String> members = new ArrayList<>();
      for (int index = 1; index < sizeBefore; index++) {
        members.add("member-" + index);
      }
      members.add(LEAVER_ID);
      StudyGroup group = group(4, true, members.toArray(new String[0]));

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result.getNumMembers()).isEqualTo(sizeBefore - 1);
      assertThat(result.getMemberIds()).hasSize(sizeBefore - 1).doesNotContain(LEAVER_ID);
      verify(studyGroupRepository, times(1)).save(group);
    }

    /** LG-2 (valid): the leaver's position in the list does not matter; order is preserved. */
    @ParameterizedTest(name = "leaver at index {0}")
    @ValueSource(ints = {0, 1, 2})
    void positionInListDoesNotMatter(int leaverIndex) {
      List<String> members = new ArrayList<>(List.of("a", "b"));
      members.add(leaverIndex, LEAVER_ID);
      StudyGroup group = group(4, true, members.toArray(new String[0]));

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result.getMemberIds()).containsExactly("a", "b");
      assertThat(result.getNumMembers()).isEqualTo(2);
    }

    /** LG-3 (valid, B): the last member leaves; the group is kept with 0 members. */
    @Test
    void lastMemberLeavesGroupIsKeptEmpty() {
      StudyGroup group = group(4, true, LEAVER_ID);

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result.getMemberIds()).isEmpty();
      assertThat(result.getNumMembers()).isZero();
      verify(studyGroupRepository).save(group);
      verify(studyGroupRepository, never()).delete(any());
    }

    /** LG-4 (no-op): the student is not a member (0 occurrences, B) -> unchanged, not saved. */
    @ParameterizedTest(name = "{0} other members")
    @ValueSource(ints = {0, 1, 3})
    void notMemberChangesNothing(int otherMembers) {
      String[] members = Collections.nCopies(otherMembers, OTHER_ID).toArray(new String[0]);
      StudyGroup group = group(4, true, members);

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result).isSameAs(group);
      assertThat(result.getNumMembers()).isEqualTo(otherMembers);
      assertThat(result.getMemberIds()).hasSize(otherMembers);
      verify(studyGroupRepository, never()).save(any());
    }

    /**
     * LG-5 (invalid data): numMembers out of step with memberIds. The count drops by the number of
     * ids removed and never goes below 0. Rows: (numMembers before, leaver copies, expected after).
     */
    @ParameterizedTest(name = "numMembers {0}, {1} copies -> {2}")
    @CsvSource({"0, 1, 0", "1, 2, 0", "2, 2, 0", "3, 2, 1", "5, 1, 4"})
    void countNeverNegative(int numMembersBefore, int leaverCopies, int expectedAfter) {
      List<String> members = new ArrayList<>(Collections.nCopies(leaverCopies, LEAVER_ID));
      members.add(OTHER_ID);
      StudyGroup group = group(6, true, members.toArray(new String[0]));
      group.setNumMembers(numMembersBefore);

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result.getNumMembers()).isEqualTo(expectedAfter);
      assertThat(result.getMemberIds()).containsExactly(OTHER_ID);
    }

    /** LG-6 (valid): isRecruiting is never changed by leaving. */
    @ParameterizedTest(name = "recruiting={0}")
    @ValueSource(booleans = {true, false})
    void recruitingFlagUnchanged(boolean recruiting) {
      StudyGroup group = group(4, recruiting, OTHER_ID, LEAVER_ID);

      StudyGroup result = studyGroupService.leaveGroup(leaver, group);

      assertThat(result.isRecruiting()).isEqualTo(recruiting);
    }

    /** LG-7 (valid): other students' ids are left untouched. */
    @Test
    void otherMembersAreUntouched() {
      StudyGroup group = group(4, true, OTHER_ID, LEAVER_ID, "x1");

      studyGroupService.leaveGroup(leaver, group);

      assertThat(group.getMemberIds()).containsExactly(OTHER_ID, "x1");
    }
  }

  /**
   * Class test: join, isMember, canJoin and leaveGroup working together on one group, the way the
   * /join and /leave handlers chain them.
   */
  @Nested
  class JoinAndLeaveTogether {

    /**
     * LC-1: a full group (2 of 2) refuses a third student; after one member leaves there is room
     * again, the newcomer joins, and the leaver is no longer a member.
     */
    @Test
    void leavingFullGroupFreesSeat() {
      StudyGroup group = group(2, true, OTHER_ID, LEAVER_ID);
      assertThat(studyGroupService.canJoin(group)).isFalse();

      assertThat(studyGroupService.isMember(leaver, group)).isTrue();
      studyGroupService.leaveGroup(leaver, group);

      assertThat(studyGroupService.isMember(leaver, group)).isFalse();
      assertThat(studyGroupService.canJoin(group)).isTrue();
      Student newcomer = student(3L, "nw0001");
      studyGroupService.joinGroup(newcomer, group);
      assertThat(group.getMemberIds()).containsExactly(OTHER_ID, "nw0001");
      assertThat(group.getNumMembers()).isEqualTo(2);
      assertThat(studyGroupService.canJoin(group)).isFalse();
    }

    /** LC-2: join then leave twice; the second leave is a no-op and the count stays correct. */
    @Test
    void joinThenLeaveTwiceRestoresOriginalState() {
      StudyGroup group = group(4, true, OTHER_ID);

      studyGroupService.joinGroup(leaver, group);
      assertThat(group.getNumMembers()).isEqualTo(2);
      studyGroupService.leaveGroup(leaver, group);
      studyGroupService.leaveGroup(leaver, group);

      assertThat(group.getMemberIds()).containsExactly(OTHER_ID);
      assertThat(group.getNumMembers()).isEqualTo(1);
      assertThat(studyGroupService.isMember(other, group)).isTrue();
      // one save for the join, one for the first leave, none for the repeat
      verify(studyGroupRepository, times(2)).save(group);
    }
  }
}
