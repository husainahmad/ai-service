package com.harmoni.pos.ai.domain.exception;

/**
 * Thrown when a request reaches the agent without a trusted caller identity in
 * its gateway headers.
 */
public class MissingCallerException extends RuntimeException {

    public MissingCallerException() {
        super("Authenticated caller identity is required");
    }
}
