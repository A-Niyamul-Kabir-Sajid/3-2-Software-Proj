package edu.kuet.classsync.poll;

import edu.kuet.classsync.classroom.ClassSection;
import edu.kuet.classsync.classroom.ClassroomMember;
import edu.kuet.classsync.classroom.ClassroomService;
import edu.kuet.classsync.classroom.feed.ClassroomAuthorshipGuard;
import edu.kuet.classsync.classroom.feed.ClassroomDtos.AuthorSummary;
import edu.kuet.classsync.classroom.feed.ClassroomTagSupport;
import edu.kuet.classsync.classroom.feed.FeedItemType;
import edu.kuet.classsync.classroom.feed.PostReferenceService;
import edu.kuet.classsync.classroom.feed.ResolvedReferenceResponse;
import edu.kuet.classsync.classroom.feed.TagFormatter;
import edu.kuet.classsync.common.exception.BadRequestException;
import edu.kuet.classsync.common.exception.ConflictException;
import edu.kuet.classsync.common.exception.ForbiddenOperationException;
import edu.kuet.classsync.common.exception.ResourceNotFoundException;
import edu.kuet.classsync.subject.entity.Subject;
import edu.kuet.classsync.user.entity.RoleName;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Classroom polling service enforcing all four combinations of voter identity
 * ({@link PollIdentityMode}) and result visibility timing ({@link PollResultVisibility}).
 */
@Service
public class ClassroomPollService {

    private final ClassroomService classrooms;
    private final ClassroomAuthorshipGuard ownership;
    private final ClassroomTagSupport tagSupport;
    private final PostReferenceService referenceService;
    private final PollRepository pollRepository;
    private final PollVoterRecordRepository voterRecordRepository;
    private final PollBallotRepository ballotRepository;

    public ClassroomPollService(
            ClassroomService classrooms,
            ClassroomAuthorshipGuard ownership,
            ClassroomTagSupport tagSupport,
            PostReferenceService referenceService,
            PollRepository pollRepository,
            PollVoterRecordRepository voterRecordRepository,
            PollBallotRepository ballotRepository) {
        this.classrooms = classrooms;
        this.ownership = ownership;
        this.tagSupport = tagSupport;
        this.referenceService = referenceService;
        this.pollRepository = pollRepository;
        this.voterRecordRepository = voterRecordRepository;
        this.ballotRepository = ballotRepository;
    }

    @Transactional(readOnly = true)
    public List<PollResponse> list(Long roomId, Long sectionId, Long subjectId, Boolean noSubject, boolean includeArchived) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        List<Poll> matching = pollRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(p -> includeArchived || p.getStatus() != PollStatus.ARCHIVED)
                .filter(p -> ClassroomTagSupport.matchesTags(p.getSections(), p.getSubjects(), sectionId, subjectId, noSubject))
                .toList();
        return toResponses(roomId, matching, viewer);
    }

    @Transactional(readOnly = true)
    public List<PollResponse> listByAuthor(Long roomId, ClassroomMember actor) {
        List<Poll> own = pollRepository.findByClassroomIdOrderByIdDesc(roomId).stream()
                .filter(p -> Objects.equals(p.getAuthor().getId(), actor.getUser().getId()))
                .toList();
        return toResponses(roomId, own, actor);
    }

    @Transactional(readOnly = true)
    public PollResponse get(Long roomId, Long pollId) {
        ClassroomMember viewer = classrooms.requireMember(roomId);
        Poll poll = findRoomPoll(roomId, pollId);
        if (poll.getStatus() == PollStatus.ARCHIVED
                && !Objects.equals(poll.getAuthor().getId(), viewer.getUser().getId())) {
            throw new ResourceNotFoundException("Poll", pollId);
        }
        return toResponses(roomId, List.of(poll), viewer).get(0);
    }

    @Transactional
    public PollResponse create(Long roomId, PollCreateRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        if (actor.getRole() != RoleName.CR && actor.getRole() != RoleName.TEACHER) {
            throw new ForbiddenOperationException("Classroom staff required to create a poll");
        }
        List<String> normalizedOptions = normalizeOptions(request.options());
        Set<ClassSection> sections = tagSupport.resolveSections(roomId, request.sectionIds());
        Set<Subject> subjects = tagSupport.resolveSubjects(request.subjectIds());

        Poll poll = new Poll(
                actor.getRoom(),
                actor.getUser(),
                request.question().trim(),
                request.identityMode(),
                request.resultVisibility());
        poll.replaceSections(sections);
        poll.replaceSubjects(subjects);
        for (int i = 0; i < normalizedOptions.size(); i++) {
            poll.addOption(new PollOption(poll, normalizedOptions.get(i), i));
        }

        Poll saved = pollRepository.save(poll);
        return toResponses(roomId, List.of(saved), actor).get(0);
    }

    @Transactional
    public PollResponse vote(Long roomId, Long pollId, PollVoteRequest request) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        if (actor.getRole() != RoleName.STUDENT) {
            throw new ForbiddenOperationException("Only approved classroom students can vote in polls");
        }
        Poll poll = findRoomPoll(roomId, pollId);
        if (poll.getStatus() != PollStatus.OPEN) {
            throw new BadRequestException("Poll is no longer open for voting");
        }
        if (voterRecordRepository.existsByPollIdAndVoterId(pollId, actor.getUser().getId())) {
            throw new ConflictException("You have already voted in this poll");
        }

        PollOption chosen = poll.getOptions().stream()
                .filter(o -> Objects.equals(o.getId(), request.optionId()))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Option " + request.optionId() + " does not belong to poll " + pollId));

        voterRecordRepository.save(new PollVoterRecord(poll, actor.getUser(), Instant.now()));
        ballotRepository.save(new PollBallot(
                poll,
                chosen,
                poll.getIdentityMode() == PollIdentityMode.NAMED ? actor.getUser() : null));

        return toResponses(roomId, List.of(poll), actor).get(0);
    }

    @Transactional
    public PollResponse close(Long roomId, Long pollId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Poll poll = findRoomPoll(roomId, pollId);
        ownership.requireCanModify(roomId, poll.getAuthor(), actor, "poll");
        if (poll.getStatus() == PollStatus.ARCHIVED) {
            throw new BadRequestException("Archived poll cannot be closed");
        }
        poll.setStatus(PollStatus.CLOSED);
        return toResponses(roomId, List.of(poll), actor).get(0);
    }

    @Transactional
    public PollResponse archive(Long roomId, Long pollId) {
        ClassroomMember actor = classrooms.requireMember(roomId);
        Poll poll = findRoomPoll(roomId, pollId);
        ownership.requireCanModify(roomId, poll.getAuthor(), actor, "poll");
        poll.setStatus(PollStatus.ARCHIVED);
        return toResponses(roomId, List.of(poll), actor).get(0);
    }

    public List<PollResponse> toResponses(Long roomId, List<Poll> polls, ClassroomMember viewer) {
        if (polls.isEmpty()) {
            return List.of();
        }
        List<Long> pollIds = polls.stream().map(Poll::getId).toList();
        Set<Long> votedIds = voterRecordRepository.findVotedPollIds(viewer.getUser().getId(), pollIds);
        Map<Long, List<PollBallot>> ballotsByPoll = ballotRepository.findByPollIdIn(pollIds).stream()
                .collect(Collectors.groupingBy(b -> b.getPoll().getId()));
        Map<String, List<ResolvedReferenceResponse>> refsByKey =
                referenceService.resolveAllForRoom(roomId, viewer.getUser());

        return polls.stream()
                .map(p -> buildResponse(
                        p,
                        viewer,
                        votedIds.contains(p.getId()),
                        ballotsByPoll.getOrDefault(p.getId(), List.of()),
                        refsByKey.getOrDefault(PostReferenceService.key(FeedItemType.POLL, p.getId()), List.of())))
                .toList();
    }

    private PollResponse buildResponse(
            Poll poll,
            ClassroomMember viewer,
            boolean hasVoted,
            List<PollBallot> ballots,
            List<ResolvedReferenceResponse> references) {
        boolean isCreator = Objects.equals(poll.getAuthor().getId(), viewer.getUser().getId());
        boolean resultsVisible = isResultsVisible(poll, isCreator, hasVoted);
        boolean exposeVoters = resultsVisible
                && isCreator
                && poll.getIdentityMode() == PollIdentityMode.NAMED;

        Map<Long, List<PollBallot>> byOption = ballots.stream()
                .collect(Collectors.groupingBy(b -> b.getOption().getId()));
        long total = ballots.size();

        List<PollOptionResponse> optionViews = poll.getOptions().stream()
                .sorted(Comparator.comparingInt(PollOption::getSortOrder).thenComparing(PollOption::getId))
                .map(opt -> {
                    if (!resultsVisible) {
                        return new PollOptionResponse(opt.getId(), opt.getLabel(), opt.getSortOrder(), null, null, null);
                    }
                    List<PollBallot> optBallots = byOption.getOrDefault(opt.getId(), List.of());
                    long count = optBallots.size();
                    double pct = total == 0 ? 0.0 : Math.round((count * 1000.0) / total) / 10.0;
                    List<AuthorSummary> voters = exposeVoters
                            ? optBallots.stream()
                                    .map(PollBallot::getVoter)
                                    .filter(Objects::nonNull)
                                    .map(ClassroomTagSupport::toAuthor)
                                    .toList()
                            : null;
                    return new PollOptionResponse(opt.getId(), opt.getLabel(), opt.getSortOrder(), count, pct, voters);
                })
                .toList();

        return new PollResponse(
                poll.getId(),
                poll.getQuestion(),
                poll.getIdentityMode(),
                poll.getResultVisibility(),
                poll.getStatus(),
                ClassroomTagSupport.toAuthor(poll.getAuthor()),
                hasVoted,
                resultsVisible,
                resultsVisible ? total : null,
                optionViews,
                ClassroomTagSupport.toSectionTags(poll.getSections()),
                ClassroomTagSupport.toSubjectTags(poll.getSubjects()),
                TagFormatter.format(poll.getSections(), poll.getSubjects()),
                references,
                poll.getCreatedAt());
    }

    private static boolean isResultsVisible(Poll poll, boolean isCreator, boolean hasVoted) {
        if (isCreator || poll.getStatus() == PollStatus.CLOSED) {
            return true;
        }
        return poll.getResultVisibility() == PollResultVisibility.AFTER_VOTE && hasVoted;
    }

    private static List<String> normalizeOptions(List<String> raw) {
        Set<String> unique = new LinkedHashSet<>();
        for (String opt : raw) {
            if (opt == null || opt.isBlank()) {
                throw new BadRequestException("Poll options cannot be blank");
            }
            unique.add(opt.trim());
        }
        if (unique.size() < 2) {
            throw new BadRequestException("Poll requires at least two distinct options");
        }
        return new ArrayList<>(unique);
    }

    private Poll findRoomPoll(Long roomId, Long pollId) {
        return pollRepository.findByIdAndClassroomId(pollId, roomId)
                .orElseThrow(() -> new ResourceNotFoundException("Poll", pollId));
    }
}
