package com.mediconnect.spring.user;

/** UC1.3. The token is the part after "#token=" in the link. */
record ResetPasswordRequest(String token, String newPassword, String confirmPassword) {

    /** The token and the passwords stay out of logs. */
    @Override
    public String toString() {
        return "ResetPasswordRequest[]";
    }
}
