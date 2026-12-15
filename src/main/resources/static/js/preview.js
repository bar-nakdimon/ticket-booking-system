"use strict";

/* TEMPORARY: sample data, only for approving the design. It will be replaced by calls to the real API. */
(() => {
	const PRICE = 199;
	const MAX_SEATS = 6;
	const taken = { 14: "SOLD", 15: "SOLD", 27: "HELD", 28: "HELD", 33: "SOLD", 46: "SOLD", 47: "SOLD", 52: "HELD" };
	const tickets = Array.from({ length: 60 }, (_, i) => ({
		id: i + 1, row: String(Math.floor(i / 10) + 1), seatNumber: i % 10 + 1, status: taken[i + 1] ?? "AVAILABLE"
	}));
	const selected = new Set([24, 25]);
	const own = new Set(); // every seat of this user, also from earlier bookings
	const current = new Set(); // the seats of the booking in the panel
	let user = "Alice";
	let status = null;
	let payment = null;
	let secondsLeft = null;
	let message = "";

	function draw() {
		const ids = current.size ? current : selected;
		const onHold = status === "On hold";
		ui.showUsers(["Alice", "Bob"], user, (name) => { user = name; draw(); });
		ui.showSeats(tickets, selected, own);
		ui.showTimer(secondsLeft);
		ui.showBooking({
			seats: tickets.filter((t) => ids.has(t.id)).map((t) => `Row ${t.row}, seat ${t.seatNumber}`),
			total: ids.size * PRICE, status, payment,
			message: message || (ids.size ? "" : `Choose up to ${MAX_SEATS} seats on the map.`),
			can: { reserve: !current.size && selected.size > 0, pay: onHold, cancel: onHold }
		});
	}

	function setOwn(ticketStatus) {
		tickets.filter((t) => current.has(t.id)).forEach((t) => { t.status = ticketStatus; });
	}

	ui.showEvent({ name: "Neon Nights Live", venueName: "Demo Arena", city: "Tel Aviv", startsAt: "2027-06-12T20:00:00", price: PRICE });
	ui.createSeats(tickets, (id) => {
		if (status === "On hold") {
			message = "Pay or cancel this booking first.";
			draw();
			return;
		}
		if (selected.delete(id)) {
			message = "";
		} else if (own.size + selected.size < MAX_SEATS) {
			current.clear(); // the earlier booking is paid, so this starts a new one
			status = payment = null;
			message = "";
			selected.add(id);
		} else {
			message = `You can have up to ${MAX_SEATS} seats for this event. Reset the demo to start over.`;
		}
		draw();
	});

	ui.$("reserve").addEventListener("click", () => {
		selected.forEach((id) => { own.add(id); current.add(id); });
		selected.clear();
		setOwn("HELD");
		status = "On hold";
		secondsLeft = 600;
		message = "The seats are yours for 10 minutes.";
		draw();
	});
	ui.$("pay").addEventListener("click", () => {
		setOwn("SOLD");
		status = "Paid";
		payment = "Succeeded";
		secondsLeft = null;
		message = "Enjoy the show! To book again, choose more seats.";
		draw();
	});
	ui.$("cancel").addEventListener("click", () => {
		setOwn("AVAILABLE");
		current.forEach((id) => own.delete(id));
		current.clear();
		status = secondsLeft = null;
		message = "Booking cancelled. The seats are free again.";
		draw();
	});
	ui.$("reset").addEventListener("click", () => location.reload());

	const waiting = (first, second) => [{ who: first, status: "–", text: "Waiting" }, { who: second, status: "–", text: "Waiting" }];
	ui.showResponses("race-result", waiting("Alice", "Bob"));
	ui.showResponses("duplicate-result", waiting("First request", "Second request"));
	ui.$("race").addEventListener("click", () => ui.showResponses("race-result", [
		{ who: "Alice", status: "201 Created", text: "Got the seat (sample)", ok: true },
		{ who: "Bob", status: "409 Conflict", text: "Seat already taken (sample)", ok: false }]));
	ui.$("duplicate").addEventListener("click", () => ui.showResponses("duplicate-result", [
		{ who: "First request", status: "Payment #12", text: "202 Accepted (sample)", ok: true },
		{ who: "Second request", status: "Payment #12", text: "Same payment, no second charge (sample)", ok: true }]));

	setInterval(() => {
		if (secondsLeft) { ui.showTimer(--secondsLeft); }
	}, 1000);
	draw();
})();
