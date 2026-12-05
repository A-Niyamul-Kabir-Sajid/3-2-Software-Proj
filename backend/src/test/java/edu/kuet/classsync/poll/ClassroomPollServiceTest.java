package edu.kuet.classsync.poll;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import edu.kuet.classsync.classroom.Classroom;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomAuthorshipGuard;
import edu.kuet.classsync.classroom.feed.ClassroomTagSupport;
import edu.kuet.classsync.classroom.feed.PostReferenceService;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.user.entity.Role;
import edu.kuet.classsync.user.entity.RoleName;
import edu.kuet.classsync.user.entity.User;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ClassroomPollServiceTest {

    @Mock ClassroomService classrooms;
    @Mock ClassroomAuthorshipGuard ownership;
    @Mock ClassroomTagSupport tagSupport;
    @Mock PostReferenceService referenceService;
    @Mock PollRepository pollRepository;
    @Mock PollVoterRecordRepository voterRecordRepository;
    @Mock PollBallotRepository ballotRepository;

    ClassroomPollService service;

    private Classroom room;
    private User creator;
    private User student;
    private ClassroomMember creatorMember;
    private ClassroomMember studentMember;

    @BeforeEach
    void setUp() {
        service = new ClassroomPollService(
                classrooms, ownership, tagSupport, referenceService,
                pollRepository, voterRecordRepository, ballotRepository);

        room = mock(Classroom.class);
        lenient().when(room.getId()).thenReturn(1L);

        creator = User.builder().name("CR").email("cr@kuet.ac.bd").passwordHash("h")
                .role(new Role(RoleName.CR)).build();
        creator.setId(10L);
        student = User.builder().name("Stu").email("stu@kuet.ac.bd").passwordHash("h")
                .role(new Role(RoleName.STUDENT)).build();
        student.setId(20L);

        creatorMember = mock(ClassroomMember.class);
        lenient().when(creatorMember.getUser()).thenReturn(creator);
        lenient().when(creatorMember.getRole()).thenReturn(RoleName.CR);

        studentMember = mock(ClassroomMember.class);
        lenient().when(studentMember.getUser()).thenReturn(student);
        lenient().when(studentMember.getRole()).thenReturn(RoleName.STUDENT);

        lenient().when(referenceService.resolveAllForRoom(any(), any())).thenReturn(Map.of());
    }

    @Test
    void vote_anonymousPoll_storesNullVoterOnBallot_andExposesOnlyTotalsToCreator() {
        Poll poll = makePoll(100L, PollIdentityMode.ANONYMOUS, PollResultVisibility.AFTER_VOTE);
        PollOption opt1 = poll.getOptions().get(0);

        given(classrooms.requireMember(1L)).willReturn(studentMember);
        given(pollRepository.findByIdAndClassroomId(100L, 1L)).willReturn(Optional.of(poll));
        given(voterRecordRepository.existsByPollIdAndVoterId(100L, 20L)).willReturn(false);
        given(voterRecordRepository.findVotedPollIds(20L, List.of(100L))).willReturn(java.util.Set.of(100L));
        given(ballotRepository.findByPollIdIn(List.of(100L)))
                .willReturn(List.of(new PollBallot(poll, opt1, null)));

        PollResponse studentView = service.vote(1L, 100L, new PollVoteRequest(opt1.getId()));

        ArgumentCaptor<PollBallot> ballotCaptor = ArgumentCaptor.forClass(PollBallot.class);
        verify(ballotRepository).save(ballotCaptor.capture());
        assertThat(ballotCaptor.getValue().getVoter()).isNull();
        assertThat(studentView.resultsVisible()).isTrue();
        assertThat(studentView.totalVotes()).isEqualTo(1L);
        assertThat(studentView.options().get(0).voters()).isNull();

        // Even the creator sees only aggregate counts on an ANONYMOUS poll
        given(classrooms.requireMember(1L)).willReturn(creatorMember);
        given(voterRecordRepository.findVotedPollIds(10L, List.of(100L))).willReturn(java.util.Set.of());
        PollResponse creatorView = service.get(1L, 100L);
        assertThat(creatorView.totalVotes()).isEqualTo(1L);
        assertThat(creatorView.options().get(0).voters()).isNull();
    }

    @Test
    void vote_twice_throwsConflict() {
        Poll poll = makePoll(101L, PollIdentityMode.NAMED, PollResultVisibility.AFTER_VOTE);
        given(classrooms.requireMember(1L)).willReturn(studentMember);
        given(pollRepository.findByIdAndClassroomId(101L, 1L)).willReturn(Optional.of(poll));
        given(voterRecordRepository.existsByPollIdAndVoterId(101L, 20L)).willReturn(true);

        assertThatThrownBy(() -> service.vote(1L, 101L, new PollVoteRequest(poll.getOptions().get(0).getId())))
                .isInstanceOf(ConflictException.class);
        verify(ballotRepository, never()).save(any());
    }

    @Test
    void vote_afterClose_throwsBadRequest() {
        Poll poll = makePoll(102L, PollIdentityMode.ANONYMOUS, PollResultVisibility.AFTER_CLOSE);
        poll.setStatus(PollStatus.CLOSED);
        given(classrooms.requireMember(1L)).willReturn(studentMember);
        given(pollRepository.findByIdAndClassroomId(102L, 1L)).willReturn(Optional.of(poll));

        assertThatThrownBy(() -> service.vote(1L, 102L, new PollVoteRequest(poll.getOptions().get(0).getId())))
                .isInstanceOf(BadRequestException.class);
        verify(ballotRepository, never()).save(any());
    }

    @Test
    void get_afterClosePoll_withholdsTotalsFromVotedStudentUntilClosed() {
        Poll poll = makePoll(103L, PollIdentityMode.NAMED, PollResultVisibility.AFTER_CLOSE);
        PollOption opt1 = poll.getOptions().get(0);

        given(classrooms.requireMember(1L)).willReturn(studentMember);
        given(pollRepository.findByIdAndClassroomId(103L, 1L)).willReturn(Optional.of(poll));
        given(voterRecordRepository.findVotedPollIds(20L, List.of(103L))).willReturn(java.util.Set.of(103L));
        given(ballotRepository.findByPollIdIn(List.of(103L)))
                .willReturn(List.of(new PollBallot(poll, opt1, student)));

        PollResponse whileOpen = service.get(1L, 103L);
        assertThat(whileOpen.hasVoted()).isTrue();
        assertThat(whileOpen.resultsVisible()).isFalse();
        assertThat(whileOpen.totalVotes()).isNull();
        assertThat(whileOpen.options().get(0).voteCount()).isNull();
        assertThat(whileOpen.options().get(0).percentage()).isNull();
        assertThat(whileOpen.options().get(0).voters()).isNull();

        poll.setStatus(PollStatus.CLOSED);
        PollResponse afterClose = service.get(1L, 103L);
        assertThat(afterClose.resultsVisible()).isTrue();
        assertThat(afterClose.totalVotes()).isEqualTo(1L);
        assertThat(afterClose.options().get(0).voteCount()).isEqualTo(1L);
        assertThat(afterClose.options().get(0).voters()).isNull();
    }

    private Poll makePoll(Long id, PollIdentityMode identityMode, PollResultVisibility visibility) {
        Poll poll = new Poll(room, creator, "Preferred lab slot?", identityMode, visibility);
        poll.setId(id);
        PollOption o1 = new PollOption(poll, "Morning", 0);
        o1.setId(id * 10 + 1);
        PollOption o2 = new PollOption(poll, "Afternoon", 1);
        o2.setId(id * 10 + 2);
        poll.addOption(o1);
        poll.addOption(o2);
        return poll;
    }
}
