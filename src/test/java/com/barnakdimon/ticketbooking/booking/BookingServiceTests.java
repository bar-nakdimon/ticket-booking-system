package com.barnakdimon.ticketbooking.booking;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.barnakdimon.ticketbooking.common.ConflictException;
import com.barnakdimon.ticketbooking.common.InvalidRequestException;
import com.barnakdimon.ticketbooking.events.TicketService;
import com.barnakdimon.ticketbooking.users.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionOperations;

/** Business rules only, without Spring or a database. */
class BookingServiceTests {

	private static final Instant NOW = Instant.parse("2030-01-01T10:00:00Z");

	private final BookingRepository bookings = mock(BookingRepository.class);

	private final TicketService ticketService = mock(TicketService.class);

	private final HoldGate gate = mock(HoldGate.class);

	private final BookingService service = new BookingService(bookings, ticketService, mock(UserService.class), gate,
			TransactionOperations.withoutTransaction(), new BookingProperties(Duration.ofMinutes(10), 2), Clock.fixed(NOW, ZoneOffset.UTC));

	@BeforeEach
	void openGate() {
		when(gate.tryEnter(any(), any())).thenReturn(true);
	}

	@Test
	void holdExpiresAfterTheConfiguredTime() {
		when(bookings.save(any())).thenAnswer(call -> {
			Booking booking = call.getArgument(0);
			ReflectionTestUtils.setField(booking, "id", 9L); // normally set by the database
			return booking;
		});

		var response = service.hold(1, List.of(5L, 6L));

		assertThat(response)
			.isEqualTo(new BookingResponse(9, BookingStatus.HOLD, NOW.plus(Duration.ofMinutes(10)), List.of(5L, 6L)));
	}

	@Test
	void rejectsTooManyTickets() {
		assertThatThrownBy(() -> service.hold(1, List.of(5L, 6L, 7L))).isInstanceOf(InvalidRequestException.class);

		verifyNoInteractions(ticketService, bookings);
	}

	@Test
	void rejectsRepeatedTicket() {
		assertThatThrownBy(() -> service.hold(1, List.of(5L, 5L))).isInstanceOf(InvalidRequestException.class);

		verifyNoInteractions(ticketService, bookings);
	}

	@Test
	void savesNoBookingWhenTicketsAreTaken() {
		doThrow(new ConflictException("taken")).when(ticketService).hold(any());

		assertThatThrownBy(() -> service.hold(1, List.of(5L))).isInstanceOf(ConflictException.class);

		verify(bookings, never()).save(any());
		var token = ArgumentCaptor.forClass(UUID.class);
		verify(gate).tryEnter(any(), token.capture());
		verify(gate).leave(List.of(5L), token.getValue());
	}

	@Test
	void closedGateStopsTheRequestAndKeepsTheOtherHold() {
		when(gate.tryEnter(any(), any())).thenReturn(false);

		assertThatThrownBy(() -> service.hold(1, List.of(5L))).isInstanceOf(ConflictException.class);

		verifyNoInteractions(ticketService, bookings);
		verify(gate, never()).leave(any(), any());
	}

	@Test
	void doesNotSellTicketsWhenBookingIsNoLongerOnHold() {
		when(bookings.findByIdAndUserId(9, 1)).thenReturn(Optional.of(new Booking(1L, NOW, List.of(5L), UUID.randomUUID())));
		when(bookings.markPaid(anyLong(), any())).thenReturn(0);

		assertThatThrownBy(() -> service.pay(1, 9)).isInstanceOf(ConflictException.class);

		verifyNoInteractions(ticketService);
	}

	@Test
	void expiryDoesNotReleaseTicketsIfBookingWasPaidFirst() {
		when(bookings.markExpired(9, NOW)).thenReturn(0);

		service.expire(9);

		verifyNoInteractions(ticketService);
	}

}
