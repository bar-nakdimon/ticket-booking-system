package com.barnakdimon.ticketbooking.users;

/** What other modules may know about a user. It never includes the password hash. */
public record UserAccount(long id, Role role) {
}
