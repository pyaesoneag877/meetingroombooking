package com.example.meetingroombooking.booking.service;

import com.example.meetingroombooking.booking.dto.BookingSeriesResponse;
import com.example.meetingroombooking.booking.dto.CreateBookingSeriesRequest;
import com.example.meetingroombooking.booking.dto.CreateSeriesResponse;
import com.example.meetingroombooking.booking.dto.OccurrencePlan;
import com.example.meetingroombooking.booking.dto.OccurrenceStatus;
import com.example.meetingroombooking.booking.dto.SeriesActionResponse;
import com.example.meetingroombooking.booking.entity.Booking;
import com.example.meetingroombooking.booking.entity.BookingSeries;
import com.example.meetingroombooking.booking.entity.BookingStatus;
import com.example.meetingroombooking.booking.entity.Frequency;
import com.example.meetingroombooking.booking.event.SeriesChangedEvent;
import com.example.meetingroombooking.booking.repository.BookingRepository;
import com.example.meetingroombooking.booking.repository.BookingSeriesRepository;
import com.example.meetingroombooking.common.exception.BadRequestException;
import com.example.meetingroombooking.common.exception.InvalidBookingStateException;
import com.example.meetingroombooking.common.exception.ResourceNotFoundException;
import com.example.meetingroombooking.common.exception.SeriesConflictException;
import com.example.meetingroombooking.common.security.AuthenticatedUser;
import com.example.meetingroombooking.common.security.SecurityUtils;
import com.example.meetingroombooking.organization.entity.Organization;
import com.example.meetingroombooking.organization.repository.OrganizationRepository;
import com.example.meetingroombooking.organization.service.WorkingHoursPolicy;
import com.example.meetingroombooking.room.entity.MeetingRoom;
import com.example.meetingroombooking.user.entity.User;
import com.example.meetingroombooking.user.service.ActorService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BookingSeriesService {

    private static final Duration MIN_DURATION = Duration.ofMinutes(15);

    private final BookingSeriesRepository seriesRepository;
    private final BookingRepository bookingRepository;
    private final BookingSlotService slotService;
    private final WorkingHoursPolicy workingHoursPolicy;
    private final OrganizationRepository organizationRepository;
    private final BookingStatusHistoryService historyService;
    private final BookingEquipmentService equipmentService;
    private final BookingLifecycleService lifecycleService;
    private final BookingChangePolicy changePolicy;
    private final BookingViewAssembler assembler;
    private final ActorService actorService;
    private final EntityManager entityManager;
    private final ApplicationEventPublisher events;

    @Transactional
    public CreateSeriesResponse create(CreateBookingSeriesRequest request) {
        User actor = actorService.requireActiveUser();
        UUID organizationId = SecurityUtils.currentOrganizationId();
        boolean dryRun = Boolean.TRUE.equals(request.dryRun());
        boolean skipConflicts = Boolean.TRUE.equals(request.skipConflicts());

        int interval = request.intervalCount() == null ? 1 : request.intervalCount();
        Set<DayOfWeek> days = validateRecurrence(request);
        List<LocalDate> dates = RecurrenceExpander.expand(
                request.frequency(), interval, days, request.startDate(), request.endDate());
        if (dates.isEmpty()) {
            throw new BadRequestException("The recurrence produces no occurrences");
        }
        if (dates.size() > RecurrenceExpander.MAX_OCCURRENCES) {
            throw new BadRequestException("A series can have at most " + RecurrenceExpander.MAX_OCCURRENCES
                    + " occurrences (this one has " + dates.size() + ")");
        }

        // the room is locked for a real creation, so the plan below cannot go stale before we save
        MeetingRoom room = slotService.bookableRoom(request.roomId(), organizationId,
                request.attendeeCount(), !dryRun);
        ZoneId zone = zoneOf(organizationId);
        List<OccurrencePlan> plan = plan(room, organizationId, zone, dates, request);

        int available = (int) plan.stream().filter(item -> item.status() == OccurrenceStatus.AVAILABLE).count();
        int unavailable = plan.size() - available;
        if (dryRun) {
            return new CreateSeriesResponse(true, null, plan, available, unavailable);
        }
        if (available == 0 || (unavailable > 0 && !skipConflicts)) {
            throw new SeriesConflictException(describe(plan, unavailable, available == 0));
        }

        BookingStatus status = actor.getRole().isAdmin() ? BookingStatus.CONFIRMED : BookingStatus.PENDING;
        BookingSeries series = new BookingSeries();
        series.setMeetingRoom(room);
        series.setUser(actor);
        series.setTitle(request.title().trim());
        series.setPurpose(blankToNull(request.purpose()));
        series.setStartTimeOfDay(request.startTime());
        series.setEndTimeOfDay(request.endTime());
        series.setSeriesStartDate(request.startDate());
        series.setSeriesEndDate(request.endDate());
        series.setFrequency(request.frequency());
        series.setIntervalCount(interval);
        series.setDaysOfWeek(days.isEmpty() ? null
                : days.stream().sorted().map(Enum::name).collect(Collectors.joining(",")));
        series.setAttendeeCount(request.attendeeCount());
        series.setTimeZone(zone.getId());
        series.setBookingStatus(status);
        seriesRepository.saveAndFlush(series);

        boolean withEquipment = request.equipment() != null && !request.equipment().isEmpty();
        List<Booking> created = new ArrayList<>();
        try {
            for (OccurrencePlan item : plan) {
                if (item.status() != OccurrenceStatus.AVAILABLE) {
                    continue;
                }
                Booking booking = new Booking();
                booking.setMeetingRoom(room);
                booking.setUser(actor);
                booking.setBookingSeries(series);
                booking.setTitle(series.getTitle());
                booking.setPurpose(series.getPurpose());
                booking.setStartTime(item.startTime());
                booking.setEndTime(item.endTime());
                booking.setAttendeeCount(series.getAttendeeCount());
                booking.setBookingStatus(status);
                Booking saved = bookingRepository.saveAndFlush(booking);
                historyService.record(saved, null, status, actor, "Created as part of a recurring series");
                if (withEquipment) {
                    // invalid equipment throws and rolls the whole series back
                    equipmentService.apply(saved, room, request.equipment());
                }
                created.add(saved);
            }
        } catch (DataIntegrityViolationException ex) {
            throw slotService.translate(ex);
        }

        BookingSeriesResponse response = BookingSeriesResponse.from(series, assembler.toResponses(created));
        events.publishEvent(new SeriesChangedEvent(
                series.getId(), actor.getId(), SeriesChangedEvent.Kind.CREATED, created.size(), null));
        return new CreateSeriesResponse(false, response, plan, available, unavailable);
    }

    @Transactional(readOnly = true)
    public BookingSeriesResponse get(UUID seriesId) {
        AuthenticatedUser actor = SecurityUtils.currentUser();
        BookingSeries series = findSeries(seriesId);
        if (!actor.isAdmin() && !series.getUser().getId().equals(actor.userId())) {
            throw new ResourceNotFoundException("Booking series", seriesId);
        }
        return toResponse(series);
    }

    @Transactional
    public SeriesActionResponse cancel(UUID seriesId, String reason) {
        User actor = actorService.requireActiveUser();
        BookingSeries series = findManageableSeries(seriesId, actor);
        if (series.getBookingStatus() == BookingStatus.CANCELLED) {
            throw new InvalidBookingStateException("The series is already cancelled");
        }
        boolean admin = actor.getRole().isAdmin();
        boolean organizer = series.getUser().getId().equals(actor.getId());
        String cleanReason = blankToNull(reason);
        if (!organizer && cleanReason == null) {
            throw new BadRequestException("A reason is required when cancelling someone else's series");
        }

        Instant now = Instant.now();
        int cancelled = 0;
        int kept = 0;
        for (Booking booking : bookingRepository.findByBookingSeriesIdOrderByStartTimeAsc(series.getId())) {
            if (!booking.getStartTime().isAfter(now)) {
                continue; // only the occurrences from now on are part of the cancellation
            }
            entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
            if (!booking.getBookingStatus().canTransitionTo(BookingStatus.CANCELLED)) {
                continue; // already cancelled on its own, or finished
            }
            if (!admin && !changePolicy.isBeforeCutoff(booking)) {
                kept++; // too close to the start for an ordinary user
                continue;
            }
            lifecycleService.transition(booking, BookingStatus.CANCELLED, actor, cleanReason);
            cancelled++;
        }
        series.setBookingStatus(BookingStatus.CANCELLED);
        if (cancelled > 0) {
            events.publishEvent(new SeriesChangedEvent(
                    series.getId(), actor.getId(), SeriesChangedEvent.Kind.CANCELLED, cancelled, cleanReason));
        }
        return new SeriesActionResponse(cancelled, kept, toResponse(series));
    }

    @Transactional
    public SeriesActionResponse confirm(UUID seriesId) {
        User admin = actorService.requireActiveAdmin();
        BookingSeries series = findSeries(seriesId);
        entityManager.refresh(series, LockModeType.PESSIMISTIC_WRITE);
        if (series.getBookingStatus() == BookingStatus.CANCELLED) {
            throw new InvalidBookingStateException("A cancelled series cannot be confirmed");
        }

        Instant now = Instant.now();
        int confirmed = 0;
        int skipped = 0;
        for (Booking booking : bookingRepository.findByBookingSeriesIdOrderByStartTimeAsc(series.getId())) {
            if (!BookingStatus.OCCUPYING.contains(booking.getBookingStatus())) {
                continue;
            }
            entityManager.refresh(booking, LockModeType.PESSIMISTIC_WRITE);
            if (booking.getBookingStatus() != BookingStatus.PENDING) {
                continue;
            }
            if (!booking.getStartTime().isAfter(now)) {
                skipped++; // an occurrence that already started can no longer be approved
                continue;
            }
            lifecycleService.transition(booking, BookingStatus.CONFIRMED, admin, null);
            confirmed++;
        }
        if (series.getBookingStatus() == BookingStatus.PENDING) {
            series.setBookingStatus(BookingStatus.CONFIRMED);
        }
        if (confirmed > 0) {
            events.publishEvent(new SeriesChangedEvent(
                    series.getId(), admin.getId(), SeriesChangedEvent.Kind.CONFIRMED, confirmed, null));
        }
        return new SeriesActionResponse(confirmed, skipped, toResponse(series));
    }

    private Set<DayOfWeek> validateRecurrence(CreateBookingSeriesRequest request) {
        if (!request.endTime().isAfter(request.startTime())) {
            throw new BadRequestException("endTime must be after startTime");
        }
        if (Duration.between(request.startTime(), request.endTime()).compareTo(MIN_DURATION) < 0) {
            throw new BadRequestException("A booking must last at least 15 minutes");
        }
        if (request.endDate().isBefore(request.startDate())) {
            throw new BadRequestException("endDate must not be before startDate");
        }
        if (ChronoUnit.DAYS.between(request.startDate(), request.endDate()) > RecurrenceExpander.MAX_SPAN_DAYS) {
            throw new BadRequestException("A series can span at most one year");
        }

        Set<DayOfWeek> days = EnumSet.noneOf(DayOfWeek.class);
        if (request.daysOfWeek() != null) {
            days.addAll(request.daysOfWeek());
        }
        if (request.frequency() == Frequency.WEEKLY) {
            if (days.isEmpty()) {
                throw new BadRequestException("WEEKLY series need at least one day in daysOfWeek");
            }
        } else if (!days.isEmpty()) {
            throw new BadRequestException("daysOfWeek is only used with WEEKLY series");
        }
        return days;
    }

    private List<OccurrencePlan> plan(MeetingRoom room, UUID organizationId, ZoneId zone,
                                      List<LocalDate> dates, CreateBookingSeriesRequest request) {
        BiPredicate<Instant, Instant> isOpen =
                workingHoursPolicy.openCheck(room.getBranch().getId(), organizationId);
        Instant now = Instant.now();

        List<OccurrencePlan> plan = new ArrayList<>();
        for (LocalDate date : dates) {
            Instant start = date.atTime(request.startTime()).atZone(zone).toInstant();
            Instant end = date.atTime(request.endTime()).atZone(zone).toInstant();
            OccurrenceStatus status;
            if (!start.isAfter(now)) {
                status = OccurrenceStatus.PAST;
            } else if (!isOpen.test(start, end)) {
                status = OccurrenceStatus.CLOSED;
            } else if (bookingRepository.existsOverlap(room.getId(), start, end, BookingStatus.OCCUPYING)) {
                status = OccurrenceStatus.CONFLICT;
            } else {
                status = OccurrenceStatus.AVAILABLE;
            }
            plan.add(new OccurrencePlan(date, start, end, status));
        }
        return plan;
    }

    private String describe(List<OccurrencePlan> plan, long unavailable, boolean nothingBookable) {
        String sample = plan.stream()
                .filter(item -> item.status() != OccurrenceStatus.AVAILABLE)
                .limit(5)
                .map(item -> item.date() + " " + item.status())
                .collect(Collectors.joining(", "));
        String more = unavailable > 5 ? ", ..." : "";
        if (nothingBookable) {
            return "None of the " + plan.size() + " occurrences can be booked (" + sample + more + ")";
        }
        return unavailable + " of " + plan.size() + " occurrences cannot be booked (" + sample + more
                + "); choose other dates or set skipConflicts to book the rest";
    }

    private BookingSeries findSeries(UUID id) {
        return seriesRepository
                .findByIdAndMeetingRoomBranchOrganizationId(id, SecurityUtils.currentOrganizationId())
                .orElseThrow(() -> new ResourceNotFoundException("Booking series", id));
    }

    // organizer or admin only; the series row is locked so two changes to the same series queue up
    private BookingSeries findManageableSeries(UUID id, User actor) {
        BookingSeries series = findSeries(id);
        if (!actor.getRole().isAdmin() && !series.getUser().getId().equals(actor.getId())) {
            throw new ResourceNotFoundException("Booking series", id);
        }
        entityManager.refresh(series, LockModeType.PESSIMISTIC_WRITE);
        return series;
    }

    private BookingSeriesResponse toResponse(BookingSeries series) {
        List<Booking> bookings = bookingRepository.findByBookingSeriesIdOrderByStartTimeAsc(series.getId());
        return BookingSeriesResponse.from(series, assembler.toResponses(bookings));
    }

    private ZoneId zoneOf(UUID organizationId) {
        return organizationRepository.findById(organizationId)
                .map(Organization::getTimeZone)
                .map(ZoneId::of)
                .orElse(ZoneId.of("UTC"));
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}