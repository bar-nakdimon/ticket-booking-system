package com.barnakdimon.ticketbooking.security;

import java.time.Clock;
import java.time.Instant;

import com.barnakdimon.ticketbooking.users.Role;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

/** Creates signed tokens. Anyone can read a token, so it contains only an id and a role. */
@Service
public class TokenService {

	static final String ROLE_CLAIM = "role";

	private final JwtEncoder encoder;

	private final SecurityProperties properties;

	private final Clock clock;

	TokenService(JwtEncoder encoder, SecurityProperties properties, Clock clock) {
		this.encoder = encoder;
		this.properties = properties;
		this.clock = clock;
	}

	public String create(long userId, Role role) {
		Instant now = clock.instant();
		var claims = JwtClaimsSet.builder()
			.subject(Long.toString(userId))
			.claim(ROLE_CLAIM, role.name())
			.issuedAt(now)
			.expiresAt(now.plus(properties.tokenLifetime()))
			.build();
		var header = JwsHeader.with(MacAlgorithm.HS256).build();
		return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
	}

}
