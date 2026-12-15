package com.barnakdimon.ticketbooking.users;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

	/** Uses the unique index on lower(email). The argument must already be in lower case. */
	@Query("select u from User u where lower(u.email) = :email")
	Optional<User> findByLowerCaseEmail(String email);

}
