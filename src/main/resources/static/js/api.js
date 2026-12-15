"use strict";

/* The only file that talks to the server. Every action is also reported to the request log. */
const api = (() => {
	const NAMES = {
		200: "OK", 201: "Created", 202: "Accepted", 400: "Bad Request", 401: "Unauthorized", 403: "Forbidden",
		404: "Not Found", 409: "Conflict", 429: "Too Many Requests", 500: "Server Error"
	};

	let onRequest = () => {};

	/**
	 * Never throws: a failed request also returns an answer, with ok = false and a detail to show.
	 * @param quiet leaves the request out of the log, for refreshes that the user did not ask for
	 */
	async function send(method, path, { user, body, headers = {}, quiet = false } = {}) {
		const start = performance.now();
		const answer = { ok: false, status: 0, label: "No answer", body: null, detail: "The server does not answer" };
		try {
			const response = await fetch(path, {
				method,
				headers: {
					...(body && { "Content-Type": "application/json" }),
					...(user?.token && { Authorization: `Bearer ${user.token}` }),
					...headers
				},
				body: body && JSON.stringify(body)
			});
			answer.ok = response.ok;
			answer.status = response.status;
			answer.label = `${response.status} ${NAMES[response.status] ?? ""}`;
			answer.body = await response.json().catch(() => null);
			answer.detail = answer.body?.detail ?? answer.label;
		} catch {
			answer.ok = false; // the connection failed, and the default detail says so
		}
		if (!quiet) {
			onRequest({ who: user?.name ?? "Page", method, path, label: answer.label, ok: answer.ok,
				ms: Math.round(performance.now() - start) });
		}
		return answer;
	}

	async function login(user, quiet = false) {
		user.token = null;
		const answer = await send("POST", "/api/auth/login",
			{ user, body: { email: user.email, password: user.password }, quiet });
		user.token = answer.body?.token ?? null;
		return answer;
	}

	/** Tokens last 30 minutes. If the page was open for longer, log in again and repeat the request once. */
	async function sendAs(user, method, path, options = {}) {
		const answer = await send(method, path, { ...options, user });
		if (answer.status !== 401 || !(await login(user, options.quiet)).ok) {
			return answer;
		}
		return send(method, path, { ...options, user });
	}

	return {
		set onRequest(listener) { onRequest = listener; },
		login,
		demo: () => send("GET", "/api/demo", { quiet: true }),
		events: () => send("GET", "/api/events", { quiet: true }),
		tickets: (eventId) => send("GET", `/api/events/${eventId}/tickets`, { quiet: true }),
		bookings: (user) => sendAs(user, "GET", "/api/bookings", { quiet: true }),
		hold: (user, ticketIds) => sendAs(user, "POST", "/api/bookings", { body: { ticketIds } }),
		cancel: (user, bookingId) => sendAs(user, "POST", `/api/bookings/${bookingId}/cancel`),
		pay: (user, bookingId, key, quiet = false) =>
			sendAs(user, "POST", `/api/bookings/${bookingId}/pay`, { headers: { "Idempotency-Key": key }, quiet }),
		reset: (user) => sendAs(user, "POST", "/api/demo/reset")
	};
})();
