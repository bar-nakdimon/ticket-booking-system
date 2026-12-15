"use strict";

/* Draws the page from plain data. It does not know where the data comes from. */
const ui = (() => {
	const $ = (id) => document.getElementById(id);

	const money = (amount) => "₪" + amount.toLocaleString("en-US");

	/** Text is always set with textContent, so server data can never run as HTML. */
	function element(tag, className, text) {
		const node = document.createElement(tag);
		node.className = className;
		node.textContent = text;
		return node;
	}

	function showEvent({ name, venueName, city, startsAt, price }) {
		$("event-name").textContent = name;
		$("event-place").textContent = `${venueName}, ${city}`;
		$("event-date").textContent = new Date(startsAt).toLocaleString("en-GB",
			{ weekday: "short", day: "numeric", month: "short", year: "numeric", hour: "2-digit", minute: "2-digit" });
		$("event-price").textContent = money(price);
	}

	/** Creates the buttons once, so that redrawing a status can be animated and keeps the keyboard focus. */
	function createSeats(tickets, onClick) {
		const rows = new Map();
		for (const ticket of tickets) {
			if (!rows.has(ticket.row)) {
				const row = element("div", "row", "");
				row.append(element("span", "", ticket.row));
				rows.set(ticket.row, row);
			}
			const seat = element("button", "seat", ticket.seatNumber);
			seat.type = "button";
			seat.id = `ticket-${ticket.id}`;
			seat.addEventListener("click", () => onClick(ticket.id));
			rows.get(ticket.row).append(seat);
		}
		$("seats").replaceChildren(...rows.values());
	}

	function showSeats(tickets, selectedIds, ownIds) {
		for (const { id, row, seatNumber, status } of tickets) {
			const selected = selectedIds.has(id);
			const own = ownIds.has(id);
			const state = selected ? "selected" : status.toLowerCase();
			const seat = $(`ticket-${id}`);
			seat.className = `seat ${state}${own ? " mine" : ""}`;
			seat.disabled = status !== "AVAILABLE";
			seat.setAttribute("aria-pressed", selected);
			seat.setAttribute("aria-label", `Row ${row}, seat ${seatNumber}, ${state}${own ? ", yours" : ""}`);
		}
	}

	function showUsers(names, current, onClick) {
		$("users").replaceChildren(...names.map((name) => {
			const button = element("button", "", name);
			button.type = "button";
			button.setAttribute("aria-pressed", name === current);
			button.addEventListener("click", () => onClick(name));
			return button;
		}));
	}

	/** @param booking seats, total, status, payment, used, message, error and which actions are allowed */
	function showBooking({ seats, total, status, payment, used, message, error, can }) {
		const chips = element("div", "chips", "");
		chips.append(...seats.map((seat) => element("span", "", seat)));
		$("chosen").replaceChildren(seats.length ? chips : "None yet");
		$("booking-status").textContent = status ?? "–";
		$("payment-status").textContent = payment ?? "–";
		$("used").textContent = used;
		$("total").textContent = money(total);
		$("message").textContent = message;
		$("message").classList.toggle("error", Boolean(error));
		$("reserve").hidden = can.pay || can.cancel;
		$("pay").hidden = $("cancel").hidden = !$("reserve").hidden;
		$("reserve").disabled = !can.reserve;
		$("pay").disabled = !can.pay;
		$("cancel").disabled = !can.cancel;
	}

	/** @param seconds null when nothing is waiting for payment */
	function showTimer(seconds) {
		const running = seconds !== null;
		$("timer").classList.toggle("running", running);
		$("timer").textContent = running
			? `${String(Math.floor(seconds / 60)).padStart(2, "0")}:${String(seconds % 60).padStart(2, "0")}`
			: "–";
	}

	/** @param responses two items with who, status, text, and ok (leave out ok while there is no answer) */
	function showResponses(id, responses) {
		$(id).replaceChildren(...responses.map(({ who, status, text, ok }) => {
			const box = element("div", `response ${ok === undefined ? "" : ok ? "ok" : "refused"}`, who);
			box.append(element("b", "", status), text);
			return box;
		}));
	}

	/** Newest first. Only a few are kept, so that the card does not grow forever. */
	function addToLog({ who, method, path, label, ok, ms }) {
		const line = element("li", ok ? "ok" : "refused", "");
		line.append(element("span", "who", who), element("span", "path", `${method} ${path}`),
			element("b", "", label), element("span", "ms", `${ms} ms`));
		$("log").prepend(line);
		while ($("log").children.length > 8) {
			$("log").lastElementChild.remove();
		}
	}

	$("clear-log").addEventListener("click", () => $("log").replaceChildren());

	/** An empty message hides it. */
	function showProblem(message) {
		$("problem").textContent = message;
		$("problem").hidden = !message;
	}

	return { $, addToLog, showProblem, showEvent, createSeats, showSeats, showUsers, showBooking, showTimer, showResponses };
})();
