package com.nicojohn.eventreg;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nicojohn.eventreg.common.util.ManilaTime;
import com.nicojohn.eventreg.event.Event;
import com.nicojohn.eventreg.event.EventRepository;
import com.nicojohn.eventreg.event.EventStatus;
import com.nicojohn.eventreg.registration.Registration;
import com.nicojohn.eventreg.registration.RegistrationRepository;
import com.nicojohn.eventreg.registration.RegistrationStatus;
import com.nicojohn.eventreg.registration.TicketCodeGenerator;
import com.nicojohn.eventreg.staff.Role;
import com.nicojohn.eventreg.staff.StaffRepository;
import com.nicojohn.eventreg.staff.StaffUser;

/**
 * Seeds demo staff accounts and default Cebu events with dates kept relative to
 * today in Asia/Manila so event-day check-in works cleanly after a fresh start.
 */
@Component
public class DataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DataSeeder.class);

    private final EventRepository eventRepository;
    private final RegistrationRepository registrationRepository;
    private final StaffRepository staffRepository;
    private final TicketCodeGenerator ticketCodeGenerator;
    private final Clock clock;

    public DataSeeder(
            EventRepository eventRepository,
            RegistrationRepository registrationRepository,
            StaffRepository staffRepository,
            TicketCodeGenerator ticketCodeGenerator,
            Clock clock) {
        this.eventRepository = eventRepository;
        this.registrationRepository = registrationRepository;
        this.staffRepository = staffRepository;
        this.ticketCodeGenerator = ticketCodeGenerator;
        this.clock = clock;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        ensureDemoStaffAccounts();

        LocalDate today = LocalDate.now(clock.withZone(ManilaTime.ZONE));
        Instant now = Instant.now(clock);

        if (eventRepository.count() > 0) {
            refreshSeededEventDates(today);
            return;
        }

        // Today 8:00 AM - 11:59 PM, cap 30, 3 confirmed -> 27 of 30 spots left
        Event s1 = eventRepository.save(new Event(
                "Cebu Dev Meetup 2026",
                "Monthly gathering for Cebu software engineers, students, and builders. Talks, lightning demos, and networking.",
                "Ayala Center Cebu, Function Room 2",
                ManilaTime.atManilaTime(today, 8, 0),
                ManilaTime.atManilaTime(today, 23, 59),
                30,
                EventStatus.PUBLISHED,
                "CDM",
                now));

        // Upcoming workshop: Today + 7 days, 1:00 PM - 5:00 PM, cap 50
        eventRepository.save(new Event(
                "Cebu Web Design Workshop",
                "Hands-on UI layout, typography, and responsive mobile design session for web developers.",
                "IT Park, Lahug, Cebu City",
                ManilaTime.atManilaTime(today.plusDays(7), 13, 0),
                ManilaTime.atManilaTime(today.plusDays(7), 17, 0),
                50,
                EventStatus.PUBLISHED,
                "CWD",
                now));

        // Full upcoming event: Today + 3 days, 6:00 PM - 9:00 PM, cap 5, 5 confirmed
        Event s3 = eventRepository.save(new Event(
                "Cebu Startup Pitch Night",
                "Early-stage founders from Cebu pitch their products in 5-minute lightning rounds.",
                "Cebu Business Park",
                ManilaTime.atManilaTime(today.plusDays(3), 18, 0),
                ManilaTime.atManilaTime(today.plusDays(3), 21, 0),
                5,
                EventStatus.PUBLISHED,
                "CSP",
                now));

        // Past event: Today - 7 days, 9:00 AM - 3:00 PM, cap 40, 2 confirmed
        Event s4 = eventRepository.save(new Event(
                "Cebu Code Camp",
                "Full-day coding bootcamp and collaborative build sprint.",
                "USC Talamban",
                ManilaTime.atManilaTime(today.minusDays(7), 9, 0),
                ManilaTime.atManilaTime(today.minusDays(7), 15, 0),
                40,
                EventStatus.PUBLISHED,
                "CCC",
                now.minusSeconds(7 * 86400L)));

        // Sample confirmed attendees for Cebu Dev Meetup 2026
        seedConfirmed(s1, now, List.of(
                new SeedAttendee("Ana Reyes", "ana.reyes@example.com", "09171000001"),
                new SeedAttendee("Marco Lim", "marco.lim@example.com", "09171000002"),
                new SeedAttendee("Sofia Tan", "sofia.tan@example.com", "09171000003")
        ));

        // Fill capacity for Cebu Startup Pitch Night so waitlist flows can be tested
        seedConfirmed(s3, now, List.of(
                new SeedAttendee("Carlos Bautista", "carlos.bautista@example.com", "09181000001"),
                new SeedAttendee("Elena Navarro", "elena.navarro@example.com", "09181000002"),
                new SeedAttendee("Rafael Aquino", "rafael.aquino@example.com", "09181000003"),
                new SeedAttendee("Bianca Ramos", "bianca.ramos@example.com", "09181000004"),
                new SeedAttendee("Diego Mendoza", "diego.mendoza@example.com", "09181000005")
        ));

        // Past event attendees
        seedConfirmed(s4, now.minusSeconds(7 * 86400L), List.of(
                new SeedAttendee("Liza Torres", "liza.torres@example.com", "09191000001"),
                new SeedAttendee("Paolo Garcia", "paolo.garcia@example.com", "09191000002")
        ));

        log.info("Seeded default Cebu events relative to date {}", today);
    }

    private void refreshSeededEventDates(LocalDate today) {
        for (Event event : eventRepository.findAll()) {
            switch (event.getCodePrefix()) {
                case "CDM" -> event.updateSchedule(
                        ManilaTime.atManilaTime(today, 8, 0),
                        ManilaTime.atManilaTime(today, 23, 59));
                case "CWD" -> event.updateSchedule(
                        ManilaTime.atManilaTime(today.plusDays(7), 13, 0),
                        ManilaTime.atManilaTime(today.plusDays(7), 17, 0));
                case "CSP" -> event.updateSchedule(
                        ManilaTime.atManilaTime(today.plusDays(3), 18, 0),
                        ManilaTime.atManilaTime(today.plusDays(3), 21, 0));
                case "CCC" -> event.updateSchedule(
                        ManilaTime.atManilaTime(today.minusDays(7), 9, 0),
                        ManilaTime.atManilaTime(today.minusDays(7), 15, 0));
                default -> {}
            }
        }
        log.info("Refreshed seeded event schedules (S1-S4) relative to Cebu date {}", today);
    }

    private void ensureDemoStaffAccounts() {
        if (staffRepository.findByUsernameIgnoreCase("organizer").isEmpty()) {
            staffRepository.save(new StaffUser(
                    "Demo Organizer",
                    "organizer",
                    "$2a$10$egNwOY1w/P.xOI1N4I/PXOyAQS9TEg6auvAmf1dE1PWI5D0p0v6.2",
                    Role.ORGANIZER));
        }
        if (staffRepository.findByUsernameIgnoreCase("doorstaff").isEmpty()) {
            staffRepository.save(new StaffUser(
                    "Demo Door Staff",
                    "doorstaff",
                    "$2a$10$btND1kXv/2RzSlakhhzGkeomBg2KjE0kcI.8TXYNTd.DJRX3FmTTq",
                    Role.DOOR_STAFF));
        }
    }

    private void seedConfirmed(Event event, Instant registeredAt, List<SeedAttendee> attendees) {
        for (SeedAttendee attendee : attendees) {
            String code;
            do {
                code = ticketCodeGenerator.generate(event.getCodePrefix());
            } while (registrationRepository.existsByTicketCode(code));

            registrationRepository.save(new Registration(
                    event,
                    attendee.fullName(),
                    attendee.email(),
                    attendee.mobile(),
                    code,
                    RegistrationStatus.CONFIRMED,
                    registeredAt));
        }
    }

    private record SeedAttendee(String fullName, String email, String mobile) {}
}
