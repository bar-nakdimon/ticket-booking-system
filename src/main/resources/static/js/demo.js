"use strict";

/* Connects the page to the API. The server decides everything; this file only sends requests and shows the answers. */
(() => {
	const MAX_SEATS = 6;
	const LIMIT_REACHED = `You can have up to ${MAX_SEATS} seats for this event. Reset the demo to start over.`;
	const REFRESH_MS = 2000;
	/** The server may answer with a seat map that is up to two seconds old, so our own changes win for a moment. */
	const OWN_CHANGE_MS = 3000;

	let event;
	let users = [];
	let user; // the one in the booking panel
	let tickets = new Map();
	let ownChanges = new Map();
	let busy = false;

	const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));
	const seatName = (id) => `Row ${tickets.get(id).row}, seat ${tickets.get(id).seatNumber}`;
	const isOnHold = (booking) => booking?.status === "HOLD" && Date.parse(booking.expiresAt) > Date.now();
	const activeSeats = (owner) => owner.bookings.filter((b) => isOnHold(b) || b.status === "PAID").flatMap((b) => b.ticketIds);

	// Reading from the server

	async function loadEvent(eventId) {
		const [events, list] = await Promise.all([api.events(), api.tickets(eventId)]);
		const details = events.body?.find?.(({ id }) => id === eventId);
		if (!details || !list.ok) {
			throw new Error("The demo event could not be loaded. Refresh the page to try again.");
		}
		event = { ...details, price: list.body[0].price };
		ownChanges = new Map();
		tickets = new Map(list.body.map((ticket) => [ticket.id, ticket]));
		ui.showEvent(event);
		ui.createSeats(list.body, toggleSeat);
		for (const each of users) {
			each.selected = new Set();
			each.booking = null;
			each.payment = null;
			each.message = "";
			await loadBookings(each);
			each.booking = each.bookings.find(isOnHold) ?? null; // continue after the page was refreshed
		}
	}

	async function loadBookings(owner) {
		const answer = await api.bookings(owner);
		if (answer.ok) {
			owner.bookings = answer.body.filter((booking) => tickets.has(booking.ticketIds[0]));
			owner.booking = owner.bookings.find(({ id }) => id === owner.booking?.id) ?? null;
		}
	}

	async function refreshSeats() {
		const loadedFor = event.id;
		const answer = await api.tickets(event.id);
		ui.showProblem(answer.ok ? "" : `${answer.detail}. Trying again every few seconds.`);
		if (!answer.ok || loadedFor !== event.id) {
			return;
		}
		for (const ticket of answer.body) {
			const change = ownChanges.get(ticket.id);
			tickets.set(ticket.id, change && change.until > Date.now() ? { ...ticket, status: change.status } : ticket);
		}
		for (const each of users) {
			const lost = [...each.selected].filter((id) => tickets.get(id).status !== "AVAILABLE");
			if (lost.length) {
				lost.forEach((id) => each.selected.delete(id));
				each.message = "Someone else just took a seat you selected.";
			}
		}
		draw();
	}

	function setSeats(ids, status) {
		for (const id of ids) {
			tickets.set(id, { ...tickets.get(id), status });
			ownChanges.set(id, { status, until: Date.now() + OWN_CHANGE_MS });
		}
	}

	// Drawing

	function draw() {
		const { selected } = user;
		const paidSeats = user.bookings.filter(({ status }) => status === "PAID").flatMap(({ ticketIds }) => ticketIds);
		const booking = user.booking?.status === "PAID" ? null : user.booking;
		// With nothing in progress, show everything the user paid for, also from several bookings.
		const showPaid = !booking && !selected.size && paidSeats.length > 0;
		const used = activeSeats(user).length;
		const onHold = isOnHold(booking);
		const expired = booking?.status === "HOLD" && !onHold;
		const ids = (booking?.ticketIds ?? (showPaid ? paidSeats : [...selected])).toSorted((a, b) => a - b);
		const status = { HOLD: "On hold", PAID: "Paid", EXPIRED: "Expired", CANCELLED: "Cancelled" };
		const paymentStatus = { PENDING: "Processing", SUCCEEDED: "Succeeded", FAILED: "Failed", REFUNDED: "Refunded" };
		ui.showUsers(users.map(({ name }) => name), user.name, (name) => {
			user = users.find((each) => each.name === name);
			draw();
		});
		ui.showSeats([...tickets.values()], selected, new Set(activeSeats(user)));
		ui.showTimer(onHold ? Math.ceil((Date.parse(booking.expiresAt) - Date.now()) / 1000) : null);
		ui.showBooking({
			seats: ids.map(seatName),
			total: ids.reduce((sum, id) => sum + tickets.get(id).price, 0),
			status: expired ? "Expired" : showPaid ? "Paid" : status[booking?.status],
			payment: paymentStatus[showPaid ? "SUCCEEDED" : booking && user.payment],
			used: `${used} of ${MAX_SEATS}`,
			message: user.message || (expired ? "The time to pay ended. Choose seats to try again."
				: onHold || selected.size ? "" : used < MAX_SEATS ? `You can choose up to ${MAX_SEATS - used} ${used ? "more " : ""}seats on the map.`
				: LIMIT_REACHED),
			error: user.error,
			can: {
				reserve: !busy && selected.size > 0,
				pay: !busy && onHold && user.payment !== "PENDING",
				cancel: !busy && onHold
			}
		});
		for (const id of ["race", "duplicate", "reset"]) {
			ui.$(id).disabled = busy;
		}
	}

	function say(owner, message, error = false) {
		owner.message = message;
		owner.error = error;
	}

	/** One action at a time, so that a double click cannot start a second one. */
	async function run(action) {
		if (busy) {
			return;
		}
		busy = true;
		draw();
		try {
			await action();
		} finally {
			busy = false;
			draw();
		}
	}

	// Booking

	function toggleSeat(id) {
		if (busy) {
			return;
		}
		if (isOnHold(user.booking)) {
			say(user, "Pay or cancel this booking first.");
		} else if (user.selected.delete(id)) {
			say(user, "");
		} else if (activeSeats(user).length + user.selected.size < MAX_SEATS) {
			user.booking = user.payment = null; // the last booking is finished, so this starts a new one
			user.selected.add(id);
			say(user, "");
		} else {
			say(user, LIMIT_REACHED);
		}
		draw();
	}

	async function reserve() {
		const owner = user;
		const answer = await api.hold(owner, [...owner.selected]);
		if (!answer.ok) {
			say(owner, answer.detail, true);
			return;
		}
		owner.selected.clear();
		owner.payment = null;
		owner.booking = answer.body;
		owner.bookings.unshift(answer.body);
		setSeats(answer.body.ticketIds, "HELD");
		say(owner, "The seats are yours until the timer ends.");
	}

	/** The same booking and attempt always give the same key, so paying again after a page refresh is safe. */
	function paymentKey(owner) {
		return `demo-booking-${owner.booking.id}-attempt-${owner.attempts.get(owner.booking.id) ?? 1}`;
	}

	async function pay() {
		const owner = user;
		const key = paymentKey(owner);
		const answer = await api.pay(owner, owner.booking.id, key);
		if (!answer.ok) {
			say(owner, answer.detail, true);
			await loadBookings(owner);
			return;
		}
		say(owner, "Payment accepted. Kafka is delivering it to the payment service.");
		followPayment(owner, owner.booking, key, answer.body.status);
	}

	/** Charging happens in the background, so ask again with the same key until there is a result. */
	async function followPayment(owner, booking, key, status) {
		const stillShown = () => owner.booking?.id === booking.id;
		for (let i = 0; status === "PENDING" && i < 60; i++) {
			if (stillShown()) {
				owner.payment = status;
				draw();
			}
			await wait(500);
			const answer = await api.pay(owner, booking.id, key, true);
			status = answer.body?.status ?? status;
		}
		if (!tickets.has(booking.ticketIds[0])) {
			return status; // the demo was reset meanwhile
		}
		if (status === "SUCCEEDED") {
			setSeats(booking.ticketIds, "SOLD");
		}
		await loadBookings(owner);
		if (stillShown()) {
			const ended = !isOnHold(owner.booking) && owner.booking.status !== "PAID";
			owner.payment = status;
			if (status === "FAILED") {
				owner.attempts.set(booking.id, (owner.attempts.get(booking.id) ?? 1) + 1);
			}
			say(owner, {
				SUCCEEDED: activeSeats(owner).length < MAX_SEATS ? "Enjoy the show! To book again, choose more seats."
					: `Enjoy the show! You have all ${MAX_SEATS} seats that one user can book.`,
				FAILED: ended ? "The booking ended before the charge, so no money was taken."
					: "The payment failed, and no money was taken.",
				REFUNDED: "The booking ended during the charge, so the money was returned.",
				PENDING: "The payment is still being processed. Refresh the page later to see the result."
			}[status], status === "FAILED" && !ended);
		}
		draw();
		return status;
	}

	async function cancel() {
		const owner = user;
		const booking = owner.booking;
		const answer = await api.cancel(owner, booking.id);
		if (answer.ok) {
			setSeats(booking.ticketIds, "AVAILABLE");
			say(owner, "Booking cancelled. The seats are free again.");
		} else {
			say(owner, answer.detail, true);
		}
		await loadBookings(owner);
		if (answer.ok && owner.payment !== "PENDING") {
			owner.booking = null;
		}
	}

	// Experiments

	const waiting = (first, second, text) => [first, second].map((who) => ({ who, status: "–", text }));

	function findFreeSeat(owners) {
		if (owners.some((owner) => activeSeats(owner).length >= MAX_SEATS)) {
			return { problem: `${owners.find((owner) => activeSeats(owner).length >= MAX_SEATS).name} already has ${MAX_SEATS} seats. Reset the demo first.` };
		}
		const free = [...tickets.values()].filter(({ id, status }) =>
			status === "AVAILABLE" && !users.some(({ selected }) => selected.has(id)));
		return free.length ? { seat: free[Math.floor(Math.random() * free.length)].id }
			: { problem: "There is no free seat left. Reset the demo first." };
	}

	async function race() {
		const { seat, problem } = findFreeSeat(users);
		if (problem) {
			ui.showResponses("race-result", waiting(users[0].name, users[1].name, problem));
			return;
		}
		ui.showResponses("race-result", waiting(users[0].name, users[1].name, "Sending…"));
		// Random order, so that the first user does not always have a head start.
		const order = Math.random() < .5 ? users : [...users].reverse();
		const answers = new Map(await Promise.all(order.map(async (each) => [each, await api.hold(each, [seat])])));
		const show = (winnerText) => ui.showResponses("race-result", users.map((each) => {
			const answer = answers.get(each);
			return { who: each.name, status: answer.label, text: answer.ok ? winnerText : answer.detail, ok: answer.ok };
		}));
		show(`Got ${seatName(seat).toLowerCase()}`);
		const winner = users.find((each) => answers.get(each).ok);
		if (!winner) {
			return;
		}
		setSeats([seat], "HELD");
		draw();
		await wait(2000);
		if ((await api.cancel(winner, answers.get(winner).body.id)).ok) {
			setSeats([seat], "AVAILABLE");
			show(`Got ${seatName(seat).toLowerCase()}, then released it for the next race`);
		}
		await loadBookings(winner);
	}

	async function payTwice() {
		const owner = user;
		const names = ["First request", "Second request"];
		const { seat, problem } = findFreeSeat([owner]);
		if (problem) {
			ui.showResponses("duplicate-result", waiting(...names, problem));
			return;
		}
		ui.showResponses("duplicate-result", waiting(...names, "Sending…"));
		const hold = await api.hold(owner, [seat]);
		if (!hold.ok) {
			ui.showResponses("duplicate-result", waiting(...names, hold.detail));
			return;
		}
		const booking = hold.body;
		setSeats([seat], "HELD");
		const key = `demo-twice-${booking.id}`;
		const answers = await Promise.all([api.pay(owner, booking.id, key), api.pay(owner, booking.id, key)]);
		const same = answers.every(({ ok, body }) => ok && body.id === answers[0].body?.id);
		const show = (text) => ui.showResponses("duplicate-result", answers.map(({ ok, label, body, detail }, i) =>
			({ who: names[i], status: ok ? `Payment #${body.id}` : label, text: ok ? `${label}. ${text}` : detail, ok })));
		show("Processing…");
		const result = await followPayment(owner, booking, key, "PENDING");
		show(result === "SUCCEEDED" && same ? `Same payment, charged once for ${seatName(seat).toLowerCase()}`
			: `Payment status: ${result.toLowerCase()}`);
	}

	async function reset() {
		const answer = await api.reset(user);
		if (!answer.ok) {
			say(user, answer.detail, true);
			return;
		}
		await loadEvent(answer.body.eventId);
		showIdleExperiments();
		say(user, "A new event with 60 free seats is ready.");
	}

	// Start

	function showIdleExperiments() {
		ui.showResponses("race-result", waiting(...users.map(({ name }) => name), "Not sent yet"));
		ui.showResponses("duplicate-result", waiting("First request", "Second request", "Not sent yet"));
	}

	async function start() {
		api.onRequest = ui.addToLog;
		const demo = await api.demo();
		if (!demo.ok) {
			throw new Error(demo.status === 404
				? "The live demo is off. Start the application with the dev profile to use it."
				: demo.detail);
		}
		users = demo.body.users.map((each) => ({ ...each, bookings: [], selected: new Set(), attempts: new Map() }));
		user = users[0];
		for (const answer of await Promise.all(users.map((each) => api.login(each)))) {
			if (!answer.ok) {
				throw new Error(`A demo user could not log in: ${answer.detail}`);
			}
		}
		await loadEvent(demo.body.eventId);
		showIdleExperiments();
		draw();

		const buttons = { reserve, pay, cancel, race, duplicate: payTwice, reset };
		for (const [id, action] of Object.entries(buttons)) {
			ui.$(id).addEventListener("click", () => run(action).catch(({ message }) => ui.showProblem(message)));
		}
		setInterval(() => document.hidden || refreshSeats(), REFRESH_MS);
		setInterval(() => isOnHold(user.booking) && draw(), 1000);
	}

	start().catch(({ message }) => ui.showProblem(message));
})();
