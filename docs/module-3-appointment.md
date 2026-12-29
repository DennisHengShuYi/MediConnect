# Module 3 — Appointment Management

## Scope
The implementation follows the existing IAppointmentService contract and uses only
mediconnect-api for calls to other business components. Both components implement
the same rules independently and share the same MySQL table/column names.

- Spring Boot: JPA entities and store, Spring-managed transactions, REST controllers,
  application events, scheduled reminders.
- OSGi: JDBC store, Declarative Services, HTTP Whiteboard servlets, EventAdmin,
  hourly executor stopped when the component is deactivated.
- Shared application pages: appointments, notifications and a simulated consultation
  room, with role-specific actions. The route does not provide real video.
- All nine Module 3 use cases and UC2.5a leave/deactivation flagging; service
  methods used by Medical Records and Billing are included.

## Rules and design decisions
- An appointment is 30 minutes. Available start times increment by 30 minutes
  from each working-hours range's start; an entire slot must fit in the range.
- Booking/rescheduling checks the doctor's active status, working hours, leave,
  and overlaps with existing BOOKED appointments. It rejects past times and
  overlapping bookings for the same patient as well as the same doctor.
- Reason is mandatory and limited to 500 characters (suggested rule).
- A booked appointment may be cancelled or rescheduled while upcoming, or while
  flagged Needs Reschedule. Rescheduling retains the link and clears the flag
  and reminder marker; it does not change doctors.
- Only the owning patient or treating doctor can change an appointment; the
  treating doctor can mark a non-flagged booked appointment complete or no-show
  from its scheduled start time onward. The completion event is sent after commit.
- Leave dates are inclusive. Doctor deactivation flags all upcoming bookings.
  A flag is not a separate status. Repeated events do not create duplicate notices
  for an already-flagged appointment.
- In-app reminders are created by an hourly job for future, non-flagged booked
  appointments that are at most 24 hours away; the marker prevents duplicates.
  The job may run later than exactly 24 hours before a booking.
- A database guard row serializes writes in both implementations, including
  simultaneous requests across the two backends. Reads require no guard.
  This deliberately prioritizes correctness and simplicity over throughput.
- Local appointment times use each backend's system time zone. Run the two
  backends in the same time zone (Malaysia time in the demonstration).
- On the current main archive, Doctor Management is incomplete. The appointment
  component can activate without the Doctor service; availability operations
  refuse until Module 2 becomes available. No fake service is used in production.
- Events are not durable; if a receiver is stopped, EventAdmin may not deliver
  its event. The project does not include an outbox or event replay.

## Run on Windows PowerShell
Use Java 17 and Docker Desktop, not the Java 25 used in a different project.

```powershell
java -version
docker compose up -d --wait
.\mvnw.cmd -pl spring/appointment,osgi/appointment -am test
.\mvnw.cmd verify
.\mvnw.cmd install -DskipTests
.\mvnw.cmd -pl spring/app spring-boot:run
```

Spring Boot: http://localhost:8080 (Swagger: /swagger-ui/index.html).
For OSGi, start Karaf 4.4.12 using Java 17, while the database is running.
Copy the currently built .kar from osgi/features/target into the running
Karaf installation's deploy directory; wait for installation and run
`bundle:list` and `bundle:diag` if a component is not Active. Open
http://localhost:8181. See the group README for the first-admin password and
database settings. Do not commit passwords or tokens.

## Endpoints
Both backends expose the same endpoints:
- GET /api/appointments?status=BOOKED&date=2027-01-04 (date is doctor-only)
- GET /api/appointments/slots?doctorId=2&date=2027-01-04
- GET /api/appointments/availability?doctorId=2&startTime=2027-01-04T10:00:00
- POST /api/appointments — doctorId, startTime, reason
- PUT /api/appointments/{id}/reschedule — startTime
- POST /api/appointments/{id}/cancel
- POST /api/appointments/{id}/complete
- POST /api/appointments/{id}/no-show
- GET /api/notifications
- POST /api/notifications/{id}/open

## Testing and evidence for the report
- The included JUnit tests have 10 logic scenarios per backend and 7 additional
  persistence scenarios per backend. The pure logic was checked separately
  with an in-memory store; use Maven to verify the JUnit and database tests.
- Run the Postman collection docs/postman/module-3.postman_collection.json on
  each port using valid patient and doctor tokens (acquire with sign-in),
  the active doctor's account ID and a date with at least two free future slots.
  The collection books, reschedules, tests collisions, filters, cancels and
  tests role checks. Use fresh data for every run.
- Live tests requiring extra setup: mark completed/no-show after the booked
  appointment starts, check that only completed creates a bill; block leave
  on an existing booked date and see Needs Reschedule and the patient's notice;
  deactivate a doctor and see their future bookings flagged; book within 24 hours
  and wait for the reminder job; open the notification and confirm read status.
- On Karaf, use bundle:list, stop/start the appointment bundle and check
  dependent modules and HTTP behavior. If other bundles depend on the service,
  their dependent operations may temporarily become unavailable.
- Keep screenshots of each successful/negative UI or Postman result and the
  relevant source code for Section 7.3. Record actual JUnit/Postman results in
  Section 8.3, marking integration tests Partial if other services are missing.

## Validation status
Framework-neutral Java sources and the JDBC store compiled with Java 21
targeting Java 17 language/bytecode; 10 in-memory smoke scenarios passed per
backend. The three JavaScript files passed Node syntax checks. Maven itself
could not download due to the restricted development workspace, so full
framework compilation, JPA/JDBC database tests, Postman and Karaf deployment
are not yet verified. Do not report them as passed before running them locally.
