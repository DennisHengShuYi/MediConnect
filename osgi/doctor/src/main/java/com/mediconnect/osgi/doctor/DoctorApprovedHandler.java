package com.mediconnect.osgi.doctor;

import com.mediconnect.api.event.DoctorApprovedEvent;
import com.mediconnect.api.event.EventTopics;

import org.osgi.service.component.annotations.Activate;
import org.osgi.service.component.annotations.Component;
import org.osgi.service.component.annotations.Reference;
import org.osgi.service.event.Event;
import org.osgi.service.event.EventConstants;
import org.osgi.service.event.EventHandler;

/**
 * UC1.5. Creates the doctor record when an admin approves a doctor in Module 1. EventAdmin calls it for this
 * topic only. Module 1 has already saved the account, so an error here cannot undo the approval.
 */
@Component(service = EventHandler.class, property = EventConstants.EVENT_TOPIC + "=" + EventTopics.DOCTOR_APPROVED)
public class DoctorApprovedHandler implements EventHandler {

    private final DoctorTables tables;

    @Activate
    public DoctorApprovedHandler(@Reference(name = "tables") DoctorTables tables) {
        this.tables = tables;
    }

    @Override
    public void handleEvent(Event event) {
        DoctorApprovedEvent doctor = (DoctorApprovedEvent) event.getProperty(EventTopics.PAYLOAD);
        tables.inTransaction(connection -> {
            DoctorStore.insert(connection, new DoctorRecord(doctor.doctorId(), doctor.specialization(),
                    doctor.qualification(), doctor.licenceNumber(), doctor.consultationFee()));
            return null;
        });
    }
}
