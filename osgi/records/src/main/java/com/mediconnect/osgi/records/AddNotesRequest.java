package com.mediconnect.osgi.records;

/** The body of POST /api/records. The doctor is not in it, because the doctor comes from the token. */
record AddNotesRequest(Long appointmentId, String notes) {
}
