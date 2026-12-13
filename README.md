# MediConnect

A telehealth platform where patients find a doctor, book an online consultation, and receive
prescriptions and bills. It is the WIF3006 Component-Based Software Engineering project of Group 21,
built twice from the same design: once in **Spring Boot** and once in **OSGi** (Apache Karaf).

- [Where the project is now](#where-the-project-is-now)
- [Modules](#modules)
- [How the modules work together](#how-the-modules-work-together)
- [Working on your module](#working-on-your-module)
- [Rules everyone follows](#rules-everyone-follows)
- [Progress](#progress)
- [Running the current app](#running-the-current-app)

## Where the project is now

| Folder | What it is |
|---|---|
| `src/` | The original Doctor-APP, one Spring Boot application. It has not been split into modules yet. |
| `mediconnect-api/` | The agreed interfaces between the five modules. It has method names, inputs and outputs, but no working code. |

The full use case descriptions and diagrams are in the group report (the "CBSE" Google Doc).

## Modules

Write your name in the Owner column when you choose a module.

| # | Module | Owner | Interfaces to implement | Use cases |
|---|---|---|---|---:|
| 1 | User Management | | `IUserService`, `IAuthService` | 8 |
| 2 | Doctor Management | | `IDoctorService` | 8 |
| 3 | Appointment Management | | `IAppointmentService` | 9 |
| 4 | Medical Records | | `IMedicalRecordService` | 6 |
| 5 | Prescription & Billing | | `IPrescriptionService`, `IBillingService` | 7 |

Module 3 is the largest. It also covers notifications, the hourly reminder job and UC2.5a, which flags
appointments when a doctor goes on leave or is deactivated. Every other module needs Module 1, so
build its sign-in and token check first.

## How the modules work together

A module never uses another module's classes or database tables. It either calls an interface or
listens for an event.

### Calls

| Module | Calls | To |
|---|---|---|
| Modules 2 to 5 | `IAuthService.requireUser`, `requireRole` | Check who is signed in, on every request |
| Modules 2 to 5 | `IUserService.getUser`, `getUsers` | Get names and account status |
| 2 Doctor | `IUserService.createDoctorAccount` | Create the account when an admin adds a doctor |
| 2 Doctor | `IUserService.deactivateAccount` | Close the account when an admin removes a doctor |
| 3 Appointment | `IDoctorService.getDoctor`, `getWorkingHours`, `isOnLeave` | Check that a time slot is available |
| 4 Records | `IAppointmentService.getAppointment`, `hasAppointment` | Check that the doctor may write or see a record |
| 5 Billing | `IAppointmentService.getAppointment`, `countByStatus` | Check an appointment, and count appointments for the summary |
| 5 Billing | `IDoctorService.getDoctor` | Get the consultation fee |
| 5 Billing | `IMedicalRecordService.getAllergies` | Block a medicine the patient is allergic to |

### Events

| Event | Sent by | Received by | What the receiver does |
|---|---|---|---|
| `DoctorApprovedEvent` | 1 User | 2 Doctor | Creates the doctor record |
| `DoctorDeactivatedEvent` | 1 User | 3 Appointment | Flags the doctor's upcoming appointments |
| `LeaveBlockedEvent` | 2 Doctor | 3 Appointment | Flags appointments on the leave dates |
| `AppointmentCompletedEvent` | 3 Appointment | 5 Billing | Creates the bill |

Spring Boot sends the event object with `ApplicationEventPublisher` and receives it with
`@EventListener`. OSGi sends it through EventAdmin, using the topic names in `EventTopics`.

## Working on your module

1. Open your interface in `mediconnect-api/src/main/java/com/mediconnect/api/`. The comment on each
   method names its use case.
2. Read those use cases in the report.
3. Write a class that implements the interface, for example
   `class DoctorServiceImpl implements IDoctorService`.
4. If you need a module that is not finished, write a small fake class that implements its interface
   and returns sample data. Replace it when the real one is ready.
5. Work on your own branch, open a pull request into `main`, and tick your use cases under
   [Progress](#progress) in the same pull request.

**Changing an interface:** other members' code depends on it, so agree on the change in the group
first. Then update the interface, this README and the report together.

## Rules everyone follows

| Topic | Rule |
|---|---|
| IDs | `patientId` and `doctorId` are always the user's account ID from Module 1. |
| Ownership | Module 1 owns accounts and their status. Module 2 owns doctor records, working hours and leave. |
| Admin accounts | Only an existing admin can create one. The first admin is created when the system starts for the first time. |
| Passwords | Hashed with BCrypt, and never returned by any method. |
| Appointments | Always 30 minutes. |
| Needs Reschedule | A flag on a `BOOKED` appointment, not a status. |
| Consultation fee | RM 200 to RM 2,000. The default is RM 200. |
| Money | `BigDecimal`, never `double`. |
| Errors | Throw `MediConnectException` with an `ErrorCode`. The controller returns the HTTP status from that code. |

## Progress

Change ⬜ to ✅ when the part works and is merged into `main`.

### Module 1: User Management

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC1.1 Register Account with Role | ⬜ | ⬜ | ⬜ |
| UC1.2 Sign In / Sign Out | ⬜ | ⬜ | ⬜ |
| UC1.3 Reset Forgotten Password | ⬜ | ⬜ | ⬜ |
| UC1.3a Send Reset Token by Email | ⬜ | ⬜ | ⬜ |
| UC1.4 Update Own Profile | ⬜ | ⬜ | ⬜ |
| UC1.5 Approve Doctor Account | ⬜ | ⬜ | ⬜ |
| UC1.6 Deactivate Account | ⬜ | ⬜ | ⬜ |
| UC1.7 List Patients | ⬜ | ⬜ | ⬜ |

### Module 2: Doctor Management

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC2.1 Search Doctors by Specialization | ⬜ | ⬜ | ⬜ |
| UC2.2 View Doctor Profile | ⬜ | ⬜ | ⬜ |
| UC2.3 List Doctors | ⬜ | ⬜ | ⬜ |
| UC2.4 Set Available Days and Hours | ⬜ | ⬜ | ⬜ |
| UC2.5 Block Leave Dates | ⬜ | ⬜ | ⬜ |
| UC2.5a Flag Clashing Appointments | ⬜ | ⬜ | ⬜ |
| UC2.6 Add Doctor | ⬜ | ⬜ | ⬜ |
| UC2.7 Manage Doctor Records | ⬜ | ⬜ | ⬜ |

### Module 3: Appointment Management

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC3.1 Book Appointment | ⬜ | ⬜ | ⬜ |
| UC3.1a Check Doctor Availability | ⬜ | ⬜ | ⬜ |
| UC3.1b Generate Consultation Link | ⬜ | ⬜ | ⬜ |
| UC3.2 Reschedule Appointment | ⬜ | ⬜ | ⬜ |
| UC3.3 Cancel Appointment | ⬜ | ⬜ | ⬜ |
| UC3.4 Filter Appointment History by Status | ⬜ | ⬜ | ⬜ |
| UC3.5 Mark Appointment Completed / No-show | ⬜ | ⬜ | ⬜ |
| UC3.6 Send Reminder 24 Hours Before | ⬜ | ⬜ | ⬜ |
| UC3.7 View Notifications | ⬜ | ⬜ | ⬜ |

### Module 4: Medical Records

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC4.1 Record Allergies | ⬜ | ⬜ | ⬜ |
| UC4.2 View Own Record History | ⬜ | ⬜ | ⬜ |
| UC4.3 Download Medical Record as PDF | ⬜ | ⬜ | ⬜ |
| UC4.4 Add Consultation Notes | ⬜ | ⬜ | ⬜ |
| UC4.5 Record Diagnosis | ⬜ | ⬜ | ⬜ |
| UC4.6 View Patient's Past Records | ⬜ | ⬜ | ⬜ |

### Module 5: Prescription & Billing

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC5.1 Add Prescription | ⬜ | ⬜ | ⬜ |
| UC5.1a Check Patient Allergies | ⬜ | ⬜ | ⬜ |
| UC5.2 View Prescriptions | ⬜ | ⬜ | ⬜ |
| UC5.3 Generate Bill per Completed Appointment | ⬜ | ⬜ | ⬜ |
| UC5.4 Mark Bill as Paid | ⬜ | ⬜ | ⬜ |
| UC5.5 View Total Appointments and Revenue | ⬜ | ⬜ | ⬜ |
| UC5.6 View Own Bills | ⬜ | ⬜ | ⬜ |

## Running the current app

This runs the original Doctor-APP in `src/`. You need JDK 17 and Docker Desktop.

1. Start the database: `docker compose up -d --wait`
2. Start the app.
   - Windows PowerShell: `.\mvnw.cmd spring-boot:run`
   - macOS or Linux: `bash ./mvnw spring-boot:run`
3. Open <http://localhost:8080/swagger-ui/index.html> to try the endpoints.

`docker compose down` stops the database and keeps its data. Add `-v` to delete the data too.

**Using your own MySQL instead of Docker:** set these for your terminal. Do not edit
`application.properties`, and never commit a password.

| Variable | Example |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/doctorApp` |
| `SPRING_DATASOURCE_USERNAME` | `root` |
| `SPRING_DATASOURCE_PASSWORD` | your own password |

In Windows PowerShell, use `$env:SPRING_DATASOURCE_PASSWORD = "your-password"`. On macOS or Linux, use
`export SPRING_DATASOURCE_PASSWORD="your-password"`.

If Maven reports a `JAVA_HOME` error, point `JAVA_HOME` at the folder where the JDK is installed, for
example `C:\Program Files\Java\jdk-17`.

## Credits

MediConnect extends [Doctor-APP](https://github.com/lochanpanchal/Doctor-APP-springboot) by Lochan
Panchal.
