# MediConnect

A telehealth platform where patients find a doctor, book an online consultation, and receive
prescriptions and bills. It is the WIF3006 Component-Based Software Engineering project of Group 21,
built twice from the same design: once in **Spring Boot** and once in **OSGi** (Apache Karaf).

- [Read this first](#read-this-first)
- [Where the project is now](#where-the-project-is-now)
- [Modules](#modules)
- [How the modules work together](#how-the-modules-work-together)
- [Where your code and tests go](#where-your-code-and-tests-go)
- [Working on your module](#working-on-your-module)
- [Pull request rules](#pull-request-rules)
- [Rules everyone follows](#rules-everyone-follows)
- [Progress](#progress)
- [Running the project](#running-the-project)

## Read this first

- **Run Karaf on Java 17.** The modules do not start on Java 11, which the official `apache/karaf` Docker
  image uses. See [Running the project](#running-the-project).
- **Test names matter.** End them in `Test`, or in `IT` for tests in `spring/app` that cover several
  modules. Maven can skip other names without any warning. See
  [Where your code and tests go](#where-your-code-and-tests-go).
- **OSGi database access is not set up yet.** Agree on one approach as a group before anyone starts on
  it, then write the decision in `docs/`.

## Where the project is now

| Folder | What it is |
|---|---|
| `mediconnect-api/` | The agreed interfaces between the five modules. It has method names, inputs and outputs, but no working code. |
| `spring/` | The Spring Boot version: one folder per module, plus `app/`, which starts them together. The modules are empty so far. |
| `osgi/` | The OSGi version: one folder per module, plus `features/`, which installs them in Karaf. The modules are empty so far. |
| `legacy-doctor-app/` | The original Doctor-APP, kept for reference. Copy what you need into your module. Delete this folder when everything has been rebuilt. |
| `docs/` | Diagrams and decisions. |

The full use case descriptions and diagrams are in the group report (the "CBSE" Google Doc).

## Modules

Write your name in the Owner column when you choose a module.

| # | Module | Folder | Owner | Interfaces to implement | Use cases |
|---|---|---|---|---|---:|
| 1 | User Management | `user` | | `IUserService`, `IAuthService` | 8 |
| 2 | Doctor Management | `doctor` | | `IDoctorService` | 8 |
| 3 | Appointment Management | `appointment` | | `IAppointmentService` | 9 |
| 4 | Medical Records | `records` | | `IMedicalRecordService` | 6 |
| 5 | Prescription & Billing | `billing` | | `IPrescriptionService`, `IBillingService` | 7 |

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

## Where your code and tests go

Each module has the same layout in both versions. This is the Doctor module in Spring Boot:

```
spring/doctor/
├── pom.xml                                        libraries only this module needs
└── src/
    ├── main/java/com/mediconnect/spring/doctor/   your code
    └── test/java/com/mediconnect/spring/doctor/   your tests
        └── fake/                                  fake versions of unfinished modules
```

The OSGi version is the same, under `osgi/doctor/` and `com.mediconnect.osgi.doctor`.

| Kind of test | Where | Name |
|---|---|---|
| One class in your module | `src/test/java/` in your module, same package as the class | `DoctorServiceImplTest` |
| Several modules working together | `spring/app/src/test/java/` | `BookingFlowIT` |

Use these name endings, or Maven can skip your test without any warning.
Every pull request runs all of them automatically. If the check fails, download `test-reports` from the
run to see which test broke.

Your module can only use `mediconnect-api`. Using another module's class directly does not compile.

## Working on your module

1. Open your interface in `mediconnect-api/src/main/java/com/mediconnect/api/`. The comment on each
   method names its use case.
2. Read those use cases in the report.
3. Write a class in your module's folder that implements the interface, for example
   `class DoctorServiceImpl implements IDoctorService`.
4. If you need a module that is not finished, write a small fake class that implements its interface
   and returns sample data, in your `fake` test package. Delete it when the real one is ready.
5. Work on your own branch and tick your use cases under [Progress](#progress). Then open a pull
   request, following the [pull request rules](#pull-request-rules).

**Changing an interface:** other members' code depends on it, so agree on the change in the group
first. Then update the interface, this README and the report together.

## Pull request rules

GitHub enforces these on `main`, for everyone:

| Rule | What it means for you |
|---|---|
| No direct pushes | Every change goes through a pull request. Force pushes and deleting `main` are blocked too. |
| The check must pass | `build-and-test` builds every module and runs every test. A red cross blocks the merge. |
| Your branch must be up to date | If `main` has changed, click **Update branch** on your pull request and wait for the check again. |
| Comments must be resolved | Answer or fix each review comment, then click **Resolve conversation**. |
| Only the repository owner merges | When your pull request is ready, ask @DennisHengShuYi to merge it. |

From start to finish:

1. Start from the latest `main`:
   ```
   git switch main
   git pull
   git switch -c feat/doctor-search
   ```
2. Write your code and its tests, then run `.\mvnw.cmd verify` (`bash ./mvnw verify` on macOS or Linux).
   This is the same build the check runs. The database must be running, see
   [Running the project](#running-the-project).
3. Commit only your own files, then push your branch:
   ```
   git add spring/doctor README.md
   git commit -m "feat: search doctors by specialization"
   git push -u origin feat/doctor-search
   ```
4. Open a pull request into `main` on GitHub. If the check fails, fix it and push again to the same
   branch. The check restarts by itself.

Do not rename the `build-and-test` job in `.github/workflows/ci.yml`. GitHub looks for that exact name,
so renaming it blocks every merge.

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

## Running the project

You need JDK 17 and Docker Desktop. The commands are for Windows PowerShell. On macOS or Linux, use
`bash ./mvnw` instead of `.\mvnw.cmd`.

1. Start the database: `docker compose up -d --wait`
2. Build and test everything, like the check on GitHub does: `.\mvnw.cmd verify`

**Start the Spring Boot version**

1. `.\mvnw.cmd install -DskipTests`
2. `.\mvnw.cmd -pl spring/app spring-boot:run`
3. Open <http://localhost:8080/swagger-ui/index.html>. It stays empty until modules add endpoints.

**Install the OSGi version**

1. Use Karaf 4.4 **running on Java 17**. On Java 11 the modules do not start, because
   `mediconnect-api` uses Java records.
2. After `verify`, copy the `.kar` file from `osgi/features/target/` into Karaf's `deploy` folder. The
   first install needs an internet connection.
3. In the Karaf console, `bundle:list` should show every MediConnect module as `Active`.

**Start the original Doctor-APP**

1. `.\mvnw.cmd -pl legacy-doctor-app spring-boot:run`
2. Open <http://localhost:8080/swagger-ui/index.html>. Only one app can use port 8080 at a time.

**Database**

`docker compose down` stops the database and keeps its data. Add `-v` to delete the data too.

**Using your own MySQL instead of Docker:** set these for your terminal. Do not edit
`application.properties`, and never commit a password.

| Variable | Example |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/mediconnect?createDatabaseIfNotExist=true` |
| `SPRING_DATASOURCE_USERNAME` | `root` |
| `SPRING_DATASOURCE_PASSWORD` | your own password |

In Windows PowerShell, use `$env:SPRING_DATASOURCE_PASSWORD = "your-password"`. On macOS or Linux, use
`export SPRING_DATASOURCE_PASSWORD="your-password"`.

If Maven reports a `JAVA_HOME` error, point `JAVA_HOME` at the folder where the JDK is installed, for
example `C:\Program Files\Java\jdk-17`.

## Credits

MediConnect extends [Doctor-APP](https://github.com/lochanpanchal/Doctor-APP-springboot) by Lochan
Panchal.
