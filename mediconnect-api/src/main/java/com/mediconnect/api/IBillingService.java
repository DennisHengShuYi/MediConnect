package com.mediconnect.api;

import com.mediconnect.api.dto.BillDto;
import com.mediconnect.api.dto.BillStatus;
import com.mediconnect.api.dto.RevenueSummaryDto;

import java.time.LocalDate;
import java.util.List;

/**
 * Bills and revenue. Provided by the Billing component.
 * Also listens for AppointmentCompletedEvent to create the bill (UC5.3), which needs no method here.
 */
public interface IBillingService {

    /** UC5.4. A null status returns every bill. */
    List<BillDto> listBills(BillStatus status);

    /** UC5.4. Fails with CONFLICT if the bill is already paid. */
    BillDto markAsPaid(Long billId);

    /** UC5.5. A null date means no limit. */
    RevenueSummaryDto getSummary(LocalDate from, LocalDate to);

    /** UC5.6. A null status returns all of the patient's bills. */
    List<BillDto> listForPatient(Long patientId, BillStatus status);
}
