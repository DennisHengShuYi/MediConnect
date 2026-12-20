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
- [Copying the OSGi example](#copying-the-osgi-example)
- [Adding a web page](#adding-a-web-page)
- [Pull request rules](#pull-request-rules)
- [Rules everyone follows](#rules-everyone-follows)
- [Web request rules](#web-request-rules)
- [Progress](#progress)
- [Running the project](#running-the-project)

## Read this first

- **Run Karaf on Java 17.** The modules do not start on Java 11, which the official `apache/karaf` Docker
  image uses. See [Running the project](#running-the-project).
- **Test names matter.** End them in `Test`, or in `IT` for tests in `spring/app` that cover several
  modules. Maven can skip other names without any warning. See
  [Where your code and tests go](#where-your-code-and-tests-go).
- **Start your OSGi module from the example.** `osgi/example` is a small working module with a web
  address, a service, a database table and tests. See
  [Copying the OSGi example](#copying-the-osgi-example).

## Where the project is now

| Folder | What it is |
|---|---|
| `mediconnect-api/` | The agreed interfaces between the five modules. It has method names, inputs and outputs, but no working code. |
| `spring/` | The Spring Boot version: one folder per module, plus `app/`, which starts them together. Module 1 works. The others are empty so far. |
| `osgi/` | The OSGi version: one folder per module, plus `features/`, which installs them in Karaf. Module 1 works. The others are empty so far. |
| `mediconnect-web/` | The web pages. Both versions show the same ones, so you write each page once. |
| `osgi/common/` | Web code every OSGi module uses: JSON, the sign-in token and errors. No business rules go here. |
| `osgi/example/` | A working OSGi module to copy from. It is not part of MediConnect. |
| `legacy-doctor-app/` | The original Doctor-APP, kept for reference. Copy what you need into your module. Delete this folder when everything has been rebuilt. |
| `docs/` | Diagrams, decisions and the Postman files. |

The full use case descriptions and diagrams are in the group report (the "CBSE" Google Doc).

## Modules

Write your name in the Owner column when you choose a module.

| # | Module | Folder | Owner | Interfaces to implement | Use cases |
|---|---|---|---|---|---:|
| 1 | User Management | `user` | Dennis Heng Shu Yi | `IUserService`, `IAuthService` | 8 |
| 2 | Doctor Management | `doctor` | Anas Saleh Gumaan Ba Bukair | `IDoctorService` | 8 |
| 3 | Appointment Management | `appointment` | | `IAppointmentService` | 9 |
| 4 | Medical Records | `records` | Cynthia Ong Ka| `IMedicalRecordService` | 6 |
| 5 | Prescription & Billing | `billing` | | `IPrescriptionService`, `IBillingService` | 7 |

Module 3 is the largest. It also covers notifications, the hourly reminder job and UC2.5a, which flags
appointments when a doctor goes on leave or is deactivated. Every other module uses Module 1 to check who
is signed in. It works in both versions, so you can call the real `IAuthService` and `IUserService`.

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

Your module can only use `mediconnect-api` and, in OSGi, `osgi/common`. Using another module's class
directly does not compile.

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

## Copying the OSGi example

The example saves notes. Read its files in this order, and copy the parts you need into your module:

| File | Shows how to |
|---|---|
| `NoteServlet` | Answer web requests. Like a `@RestController` in Spring Boot. |
| `NoteServiceImpl` | Create your table, and read and write it. Like a `@Service` and its repository. |
| `NoteServiceImplTest` | Test your SQL with a database in memory, so you need no MySQL. |
| `NoteServletTest` | Test your web class with a fake service. |

Module 1 (`osgi/user`) is a complete module with sign-in, three tables and two events. Look there when the
example is too small.

Things to know:

- **Ask for what you need in the constructor**, with `@Activate` on the constructor and
  `@Reference(name = "...")` on each parameter. Karaf passes in the database and the other modules.
- **Your component waits until everything it asks for exists.** If you ask for `IDoctorService` and Module 2
  is not finished, Karaf shows your module as `Waiting` and its addresses answer 404. Until then, test
  with a fake.
- **Check who is signed in first.** The example has no sign-in. In your module, start every method with
  `auth.requireUser(requireToken(request))`, or `requireRole` when only some roles are allowed.
- **Give every servlet its own name** with `@HttpWhiteboardServletName`. Without it, Karaf starts only one
  servlet without a name, and the addresses of the others answer 404.
- **Each OSGi module creates its own tables when it starts.** Both versions use the same database, so use
  the same names as Spring Boot: the class `DoctorLeave` is the table `doctor_leave`, and the field
  `startDate` is the column `start_date`. An enum is a `VARCHAR(20)` column that holds its name.
- **Libraries go in your module's `pom.xml` only.** The build also adds them to Karaf, and fails if Karaf
  cannot install your module. The end of the `Unable to resolve` message names what is missing.

To see the example running, see [Running the project](#running-the-project).

**Delete the example before submission.** Delete the `osgi/example` folder, then remove its entries from
`osgi/pom.xml`, `osgi/features/pom.xml` and `osgi/features/src/main/feature/feature.xml`. Search for
`example` in those files to find them. Run `.\mvnw.cmd verify` to check that nothing was missed.

## Adding a web page

The pages are plain HTML, CSS and JavaScript in `mediconnect-web/src/main/resources/META-INF/resources/`.
Both versions show the same files, and the pages use the same addresses as Postman.

1. Make a folder for your module, for example `doctor/`. Copy `user/patients.html` and `user/patients.js`
   into it, the smallest complete page.
2. Change the title, the content and the address of the script.
3. Start the script with `await openPage('ADMIN')`, naming the roles that may open the page. Anyone else is
   sent to the home page, or to sign-in.
4. Add a line for your page in `shared/menu.js`.

`shared/app.js` has what most pages need:

| Function | What it does |
|---|---|
| `api(method, address, body)` | Calls your controller or servlet with the sign-in token, and gives you the answer |
| `onSubmit(form, action)` | Checks the fields, runs your action when the form is sent, and shows the error if it fails |
| `showTable(...)` | Shows a list as a table, or a message when it is empty |
| `showMessage(...)` | Shows a success or error message |

Things to know:

- **Hiding a page does not protect it.** Your controller or servlet must still check the role itself.
- **Use `textContent`, never `innerHTML`.** Otherwise a name containing code would run in the browser.
- **Put the rules of a field in the HTML**: `required`, `pattern`, `min` or `max`. `onSubmit` then shows an
  error under every wrong field. Except for `required`, write the message in `data-error`. See
  `user/register.html`.
- **Scripts and styles go in their own files.** The browser blocks them inside the HTML.
- **Use the colours in `shared/style.css`**, such as `var(--accent)`. They also work in dark mode.

No automatic test covers the page scripts, so try your page in both versions before you open a pull request.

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
| Errors | Throw `MediConnectException` with an `ErrorCode`. Do not catch it: shared code turns it into the answer described in [Web request rules](#web-request-rules). |

## Web request rules

Both versions use the same addresses and answers, so the same Postman requests work on both. Only the port
differs: 8080 for Spring Boot and 8181 for OSGi.

| Topic | Rule |
|---|---|
| Addresses | Start with `/api/` and use plural names, for example `/api/doctors/5/leaves`. |
| Reading | `GET` |
| Creating, or doing an action | `POST`, for example `POST /api/appointments/7/cancel` |
| Changing | `PUT` |
| Removing | `DELETE` |
| Sign-in token | In the `Authorization` header, as `Bearer <token>`. Never in the address. |
| Who is asking | Take the user from the token. Never trust a user ID sent in the request for this. |
| Success | 200 with data, 201 when something was created, 204 when there is nothing to send back |
| Dates | `2026-12-14` and `2026-12-14T09:30:00` |

**Errors** always look like this, with the matching HTTP status:

```json
{ "code": "NOT_FOUND", "message": "This doctor does not exist." }
```

| Status | Code | When |
|---:|---|---|
| 400 | `VALIDATION` | Something in the request is missing or wrong |
| 401 | `UNAUTHENTICATED` | The token is missing, or no longer valid |
| 403 | `FORBIDDEN` | Signed in, but not allowed to do this |
| 404 | `NOT_FOUND` | It does not exist |
| 405 | `METHOD_NOT_ALLOWED` | The address does not support this action, such as `DELETE` |
| 409 | `CONFLICT` | It clashes with something, such as a time slot that is already taken |
| 500 | `INTERNAL_SERVER_ERROR` | A bug or a database problem. The details are only in the log. |

One difference: for a broken request without a token, Spring Boot answers 400 and OSGi answers 401, because
Spring Boot reads the request before it checks the token.

You throw `MediConnectException` for 400, 401, 403, 404 and 409. `ApiErrorHandler` (Spring Boot) and
`JsonServlet` (OSGi) do the rest. In OSGi, an address that no module has is answered by the web server in its
own format.

To read the token in Spring Boot, use `@RequestHeader("Authorization")` and remove `Bearer ` before you pass
it to `IAuthService`. In OSGi, `requireToken(request)` does both.

**Each module has its own addresses**, so nobody clashes:

| Module | Addresses under `/api/` |
|---|---|
| 1 User Management | `auth`, `users` |
| 2 Doctor Management | `doctors` |
| 3 Appointment Management | `appointments`, `notifications` |
| 4 Medical Records | `records`, `allergies` |
| 5 Prescription & Billing | `prescriptions`, `bills`, `revenue` |

## Progress

Change ⬜ to ✅ when the part works and is merged into `main`.

### Module 1: User Management

| Use case | Spring Boot | OSGi | Tests |
|---|:---:|:---:|:---:|
| UC1.1 Register Account with Role | ✅ | ✅ | ✅ |
| UC1.2 Sign In / Sign Out | ✅ | ✅ | ✅ |
| UC1.3 Reset Forgotten Password | ✅ | ✅ | ✅ |
| UC1.3a Send Reset Token by Email | ✅ | ✅ | ✅ |
| UC1.4 Update Own Profile | ✅ | ✅ | ✅ |
| UC1.5 Approve Doctor Account | ✅ | ✅ | ✅ |
| UC1.6 Deactivate Account | ✅ | ✅ | ✅ |
| UC1.7 List Patients | ✅ | ✅ | ✅ |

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
| UC4.1 Record Allergies | ✅| ⬜ | ⬜ |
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

### Start the Spring Boot version

1. `.\mvnw.cmd install -DskipTests`
2. `.\mvnw.cmd -pl spring/app spring-boot:run`
3. Open <http://localhost:8080>. [Sign in as the first admin](#sign-in-as-the-first-admin), or register.

<http://localhost:8080/swagger-ui/index.html> lists every address. To use one that needs sign-in, call
`POST /api/auth/sign-in`, then click **Authorize** and paste the token.

### Install the OSGi version

1. Download [Karaf 4.4.12](https://repo1.maven.org/maven2/org/apache/karaf/apache-karaf/4.4.12/apache-karaf-4.4.12.zip)
   once, and unzip it outside this repository.
2. Start the database first. Then start Karaf **on Java 17** from its folder. On Java 11 the modules do
   not start, because `mediconnect-api` uses Java records.
   ```
   $env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
   bin\karaf.bat
   ```
3. After `verify`, copy the `.kar` file from `osgi/features/target/` into Karaf's `deploy` folder. The
   first install needs an internet connection. Do this again whenever you change your code, **while Karaf
   is running**. If Karaf is stopped when you copy it, Karaf ignores the file and keeps your old code.
4. In the Karaf console, `bundle:list` should show every MediConnect module as `Active`. Type `logout` to
   stop Karaf.
5. Open <http://localhost:8181>. [Sign in as the first admin](#sign-in-as-the-first-admin), or register.

### Sign in as the first admin

The first time either version starts, it makes an admin account, `admin@mediconnect.local`. Its password is
random and is written to the log **once**:

- Spring Boot: in the window where you started it.
- OSGi: run `log:display` in the Karaf console.

Both versions use the same database, so the account works in both. If you lose the password, use **Forgot
password** on the sign-in page and copy the link from the log. This needs the settings without a mail
server, because nobody receives mail for `admin@mediconnect.local`.

To choose the password yourself, set it **before the first start**:

- Spring Boot: `$env:MEDICONNECT_ADMIN_PASSWORD = "your-password"`
- OSGi: before you copy the `.kar` file, make the file `etc/com.mediconnect.user.cfg` in your Karaf folder,
  with the line `admin.password = your-password`.

### Emails

Without a mail server, MediConnect writes each email to the log instead of sending it. For the demo, copy the
link for a new password from there. To send real emails:

| | Spring Boot: set these for your terminal | OSGi: edit `etc/com.mediconnect.user.cfg` |
|---|---|---|
| Server | `SPRING_MAIL_HOST` | `mail.host` |
| Port | `SPRING_MAIL_PORT` | `mail.port` |
| Login | `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD` | `mail.username`, `mail.password` |
| Sender | `MEDICONNECT_MAIL_FROM` | `mail.from` |

Never commit a password.

### Postman

1. In Postman, import `docs/postman/module-1.postman_collection.json`.
2. In the collection's variables, set `baseUrl` to `http://localhost:8080` or `http://localhost:8181`, and
   `adminPassword` to the first admin's password. Do not save that password in the repository.
3. Run the whole collection, from top to bottom. Each run makes its own new accounts.

The request marked "By hand" needs a link from the log. Copy the part after `#token=` into `resetToken`.
Without it, that request is skipped.

### Try the OSGi example

1. In the Karaf console, run `feature:install mediconnect-example`. Run it again after each new `.kar`.
2. In another PowerShell window, add a note and then list the notes:
   ```
   Invoke-RestMethod http://localhost:8181/api/example/notes -Method Post -ContentType application/json -Body '{"text":"Hello"}'
   Invoke-RestMethod http://localhost:8181/api/example/notes
   ```

### If something goes wrong in Karaf

| You see | Do this |
|---|---|
| A module is `Waiting`, because the database was off when Karaf started | Start the database, then run `bundle:restart org.ops4j.pax.jdbc.config` |
| A module is `Waiting`, but the database is on | Run `bundle:diag`. It lists what is missing, by the names in `@Reference`. |
| Your change does not show | Copy the `.kar` file again while Karaf is running |
| Status 500 | Run `log:display` to see the error |

### Start the original Doctor-APP

1. `.\mvnw.cmd -pl legacy-doctor-app spring-boot:run`
2. Open <http://localhost:8080/swagger-ui/index.html>. Only one app can use port 8080 at a time.

### Database

`docker compose down` stops the database and keeps its data. Add `-v` to delete the data too.

**Using your own MySQL instead of Docker:** for Spring Boot, set these for your terminal. Do not edit
`application.properties`, and never commit a password.

| Variable | Example |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:mysql://localhost:3306/mediconnect?createDatabaseIfNotExist=true` |
| `SPRING_DATASOURCE_USERNAME` | `root` |
| `SPRING_DATASOURCE_PASSWORD` | your own password |

In Windows PowerShell, use `$env:SPRING_DATASOURCE_PASSWORD = "your-password"`. On macOS or Linux, use
`export SPRING_DATASOURCE_PASSWORD="your-password"`.

For OSGi, edit `etc/org.ops4j.datasource-mediconnect.cfg` in your Karaf folder instead. Karaf creates it
during the first install, uses your change straight away, and keeps it when you install again.

If Maven reports a `JAVA_HOME` error, point `JAVA_HOME` at the folder where the JDK is installed, for
example `C:\Program Files\Java\jdk-17`.

## Credits

MediConnect extends [Doctor-APP](https://github.com/lochanpanchal/Doctor-APP-springboot) by Lochan
Panchal.
