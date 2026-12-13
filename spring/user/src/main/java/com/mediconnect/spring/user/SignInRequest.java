package com.mediconnect.spring.user;

/** UC1.2. */
record SignInRequest(String email, String password) {

    /** The password stays out of logs. */
    @Override
    public String toString() {
        return "SignInRequest[email=" + email + "]";
    }
}
