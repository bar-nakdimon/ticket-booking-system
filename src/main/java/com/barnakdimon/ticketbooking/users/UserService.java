package com.barnakdimon.ticketbooking.users;

import com.barnakdimon.ticketbooking.common.NotFoundException;

import org.springframework.stereotype.Service;

@Service
public class UserService {

	private final UserRepository users;

	UserService(UserRepository users) {
		this.users = users;
	}

	public void requireExists(long userId) {
		if (!users.existsById(userId)) {
			throw new NotFoundException("User " + userId + " not found");
		}
	}

}
