package com.mediconnect.spring.user;

import java.math.BigDecimal;

/** UC1.5. The fee is RM 200 when it is left empty. */
record ApproveDoctorRequest(BigDecimal consultationFee) {
}
