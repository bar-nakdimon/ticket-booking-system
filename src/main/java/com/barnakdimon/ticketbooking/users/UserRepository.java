package com.barnakdimon.ticketbooking.users;

import java.util.Optional;

import jakarta.persistence.LockModeType;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

interface UserRepository extends JpaRepository<User, Long> {

	/** Uses the unique index on lower(email). The argument must already be in lower case. */
	@Query("select u from User u where lower(u.email) = :email")
	Optional<User> findByLowerCaseEmail(String email);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select u from User u where u.id = :id")
	Optional<User> lockById(long id);

}
