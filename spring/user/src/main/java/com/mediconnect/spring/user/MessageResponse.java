package com.mediconnect.spring.user;

/** A message for the person, when there is nothing else to send back. */
record MessageResponse(String message) {

    static final MessageResponse LINK_REQUESTED = new MessageResponse(
            "If this email address is registered, a link is on its way. If nothing arrives, please try again later.");
}
