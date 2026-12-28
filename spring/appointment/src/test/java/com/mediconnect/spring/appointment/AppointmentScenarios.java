package com.mediconnect.spring.appointment;

import com.mediconnect.api.*;
import com.mediconnect.api.dto.*;
import com.mediconnect.api.event.*;
import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Function;
import static com.mediconnect.api.dto.AppointmentStatus.*;
import static com.mediconnect.api.ErrorCode.*;
import static com.mediconnect.spring.appointment.AppointmentStore.*;

/** The same scenarios are used by both components. Runs without a live Doctor or User module. */
class AppointmentScenarios {
    static final LocalDateTime START = LocalDateTime.of(2027,1,4,10,0);
    static final Long PATIENT=1L, DOCTOR=2L, OTHER=3L;
    static class TestClock extends Clock {
        Instant instant=START.minusHours(2).atZone(ZoneOffset.UTC).toInstant();
        public ZoneId getZone(){return ZoneOffset.UTC;}
        public Clock withZone(ZoneId zone){return Clock.fixed(instant,zone);}
        public Instant instant(){return instant;}
        void at(LocalDateTime t){instant=t.toInstant(ZoneOffset.UTC);}
    }
    /** Test double for the module's persistence boundary. */
    static class MemoryStore implements AppointmentStore, Session {
        final List<Appointment> appointments=new ArrayList<>();
        final List<Notice> notices=new ArrayList<>();
        long next=1;
        public synchronized <T>T read(Function<Session,T> f){return f.apply(this);}
        public synchronized <T>T write(Function<Session,T> f){return f.apply(this);}
        public List<Appointment> appointments(){return List.copyOf(appointments);}
        public Appointment save(Appointment a){
            Appointment saved=a.id()==null?new Appointment(next++,a.patientId(),a.doctorId(),a.startTime(),a.reason(),
                    a.status(),a.needsReschedule(),a.link(),a.completedAt(),a.reminded()):a;
            appointments.removeIf(x->x.id().equals(saved.id())); appointments.add(saved); return saved;
        }
        public List<Notice> notifications(Long patient){return notices.stream().filter(n->n.patientId().equals(patient)).toList();}
        public Notice save(Notice n){
            Notice saved=n.id()==null?new Notice(next++,n.patientId(),n.type(),n.message(),n.appointmentId(),n.createdAt(),n.read()):n;
            notices.removeIf(x->x.id().equals(saved.id())); notices.add(saved); return saved;
        }
    }
    record Fixture(AppointmentLogic service, TestClock clock,List<AppointmentCompletedEvent> events,boolean[] leave,boolean[] active) {
        AppointmentDto book(LocalDateTime start){return service.book(PATIENT,new BookAppointmentRequest(DOCTOR,start,"Consultation"));}
    }
    private static <T>T proxy(Class<T> type, java.lang.reflect.InvocationHandler handler){
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(),new Class<?>[]{type},handler));
    }
    static Fixture fixture(AppointmentStore store){
        TestClock clock=new TestClock();
        List<AppointmentCompletedEvent> events=new ArrayList<>();
        boolean[] leave={false},active={true};
        IUserService users=proxy(IUserService.class,(p,m,a)-> {
            if(m.getName().equals("getUser")){
                Long id=(Long)a[0];
                return new UserDto(id,"User "+id,null,null,null,id.equals(DOCTOR)?Role.DOCTOR:Role.PATIENT,
                        AccountStatus.ACTIVE,null,null);
            }
            throw new UnsupportedOperationException(m.getName());
        });
        IDoctorService doctor=proxy(IDoctorService.class,(p,m,a)->switch(m.getName()){
            case "getDoctor" -> new DoctorDto((Long)a[0],"Doctor","General","MD","TEST",new BigDecimal("200"),active[0]);
            case "getWorkingHours" -> Arrays.stream(DayOfWeek.values()).map(day->new WorkingHoursDto(1L,day,
                    LocalTime.of(9,0),LocalTime.of(12,0))).toList();
            case "isOnLeave" -> leave[0];
            default -> throw new UnsupportedOperationException(m.getName());
        });
        return new Fixture(new AppointmentLogic(store,users,()->doctor,events::add,clock),clock,events,leave,active);
    }
    static void expect(boolean b){if(!b)throw new AssertionError("Expected condition to be true");}
    static void reject(ErrorCode code,Runnable action){
        try{ action.run(); throw new AssertionError("Expected "+code); }
        catch(MediConnectException e){expect(e.getCode()==code);}
    }
    static void bookAndAvailability(Fixture f){
        expect(f.service.checkAvailability(DOCTOR,START).available());
        AppointmentDto a=f.book(START);
        expect(a.status()==BOOKED && a.consultationLink().startsWith("/appointment/consultation.html?room="));
        expect(!f.service.checkAvailability(DOCTOR,START).available());
        reject(CONFLICT,()->f.book(START));
        expect(!f.service.getAvailableSlots(DOCTOR,START.toLocalDate()).contains(START));
        expect(f.service.getAvailableSlots(DOCTOR,START.toLocalDate()).contains(START.plusMinutes(30)));
    }
    static void availabilityBoundaries(Fixture f){
        expect(f.service.checkAvailability(DOCTOR,START.withHour(9)).available());
        expect(f.service.checkAvailability(DOCTOR,START.withHour(11).withMinute(30)).available());
        expect(!f.service.checkAvailability(DOCTOR,START.withHour(12)).available());
        expect(!f.service.checkAvailability(DOCTOR,START.plusMinutes(15)).available());
        expect(!f.service.checkAvailability(DOCTOR,START.minusDays(1)).available());
        f.leave[0]=true; expect(!f.service.checkAvailability(DOCTOR,START).available());
        f.leave[0]=false; f.active[0]=false; expect(!f.service.checkAvailability(DOCTOR,START).available());
        reject(VALIDATION,()->f.service.book(PATIENT,new BookAppointmentRequest(DOCTOR,START," ")));
    }
    static void reschedule(Fixture f){
        AppointmentDto a=f.book(START);
        AppointmentDto b=f.service.reschedule(PATIENT,a.id(),START.plusMinutes(30));
        expect(b.id().equals(a.id()) && b.startTime().equals(START.plusMinutes(30)) &&
                b.consultationLink().equals(a.consultationLink()) && !b.needsReschedule());
        reject(CONFLICT,()->f.service.reschedule(PATIENT,a.id(),START.withHour(15)));
        expect(f.service.getAppointment(a.id()).startTime().equals(b.startTime()));
        reject(FORBIDDEN,()->f.service.reschedule(OTHER,a.id(),START));
    }
    static void cancel(Fixture f){
        AppointmentDto a=f.book(START);
        reject(FORBIDDEN,()->f.service.cancel(OTHER,a.id()));
        expect(f.service.cancel(PATIENT,a.id()).status()==CANCELLED);
        reject(CONFLICT,()->f.service.cancel(PATIENT,a.id()));
        expect(f.service.checkAvailability(DOCTOR,START).available());
        expect(!f.service.hasAppointment(DOCTOR,PATIENT));
        expect(f.service.listForPatient(PATIENT,CANCELLED).size()==1);
    }
    static void complete(Fixture f){
        AppointmentDto a=f.book(START);
        reject(CONFLICT,()->f.service.markCompleted(DOCTOR,a.id()));
        f.clock.at(START.plusMinutes(30));
        reject(FORBIDDEN,()->f.service.markCompleted(OTHER,a.id()));
        AppointmentDto b=f.service.markCompleted(DOCTOR,a.id());
        expect(b.status()==COMPLETED && b.completedAt()!=null && f.events.size()==1);
        expect(f.events.get(0).appointmentId().equals(a.id()));
        reject(CONFLICT,()->f.service.markCompleted(DOCTOR,a.id()));
        expect(f.events.size()==1 && f.service.hasAppointment(DOCTOR,PATIENT));
        expect(f.service.countByStatus(START.toLocalDate(),START.toLocalDate()).get(COMPLETED)==1);
    }
    static void noShow(Fixture f){
        AppointmentDto a=f.book(START);
        f.clock.at(START);
        expect(f.service.markNoShow(DOCTOR,a.id()).status()==NO_SHOW && f.events.isEmpty());
        expect(f.service.listForDoctor(DOCTOR,NO_SHOW,START.toLocalDate()).size()==1);
        expect(f.service.listForDoctor(DOCTOR,NO_SHOW,START.toLocalDate().plusDays(1)).isEmpty());
        expect(f.service.listForPatient(OTHER,null).isEmpty());
    }
    static void reminder(Fixture f){
        AppointmentDto a=f.book(START.plusDays(2));
        f.clock.at(START.plusHours(23));
        f.service.sendReminders(); expect(f.service.listNotifications(PATIENT).isEmpty());
        f.clock.at(START.plusDays(1));
        f.service.sendReminders(); f.service.sendReminders();
        List<NotificationDto> notices=f.service.listNotifications(PATIENT);
        expect(notices.size()==1 && notices.get(0).type()==NotificationType.REMINDER);
        expect(!notices.get(0).read());
        reject(NOT_FOUND,()->f.service.openNotification(OTHER,notices.get(0).id()));
        expect(f.service.openNotification(PATIENT,notices.get(0).id()).read());
        expect(f.service.listNotifications(PATIENT).get(0).read());
        f.service.reschedule(PATIENT,a.id(),START.plusDays(2).plusMinutes(30));
        f.clock.at(START.plusDays(1).plusMinutes(30));
        f.service.sendReminders(); expect(f.service.listNotifications(PATIENT).size()==2);
    }
    static void flag(Fixture f){
        AppointmentDto a=f.book(START); AppointmentDto b=f.book(START.plusDays(1));
        f.service.flagAppointments(DOCTOR,START.toLocalDate(),START.toLocalDate());
        f.service.flagAppointments(DOCTOR,START.toLocalDate(),START.toLocalDate());
        expect(f.service.getAppointment(a.id()).needsReschedule() && f.service.getAppointment(a.id()).status()==BOOKED);
        expect(!f.service.getAppointment(b.id()).needsReschedule());
        expect(f.service.listNotifications(PATIENT).size()==1);
        f.service.reschedule(PATIENT,a.id(),START.plusDays(2));
        expect(!f.service.getAppointment(a.id()).needsReschedule());
        f.service.flagAppointments(DOCTOR,null,null);
        expect(f.service.getAppointment(a.id()).needsReschedule() && f.service.getAppointment(b.id()).needsReschedule());
    }
    static void cancelledReminder(Fixture f){
        AppointmentDto a=f.book(START);
        f.service.cancel(PATIENT,a.id());
        f.service.sendReminders();
        expect(f.service.listNotifications(PATIENT).isEmpty());
    }
    static void concurrent(Fixture f) throws Exception {
        ExecutorService pool=Executors.newFixedThreadPool(6);
        try {
            List<Callable<Boolean>> jobs=new ArrayList<>();
            for(int i=0;i<6;i++) jobs.add(()->{try{f.book(START);return true;}
                catch(MediConnectException e){expect(e.getCode()==CONFLICT); return false;}});
            int ok=0; for(Future<Boolean> result:pool.invokeAll(jobs))if(result.get())ok++;
            expect(ok==1);
        } finally {pool.shutdownNow();}
    }
}
