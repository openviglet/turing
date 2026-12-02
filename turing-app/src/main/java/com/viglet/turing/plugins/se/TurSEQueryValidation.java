package com.viglet.turing.plugins.se;

/**
 * Result of asking a search engine whether a raw sort clause or query is valid.
 *
 * @param status  outcome of the check
 * @param message engine error (INVALID) or reason the check did not run
 *                (UNAVAILABLE / UNSUPPORTED); {@code null} when VALID
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
public record TurSEQueryValidation(Status status, String message) {

    public enum Status {
        /** The engine accepted the clause. */
        VALID,
        /** The engine rejected the clause (syntax error, unknown field...). */
        INVALID,
        /** The engine could not be reached, so the clause was not checked. */
        UNAVAILABLE,
        /** The engine does not support raw clauses. */
        UNSUPPORTED
    }

    public static TurSEQueryValidation valid() {
        return new TurSEQueryValidation(Status.VALID, null);
    }

    public static TurSEQueryValidation invalid(String message) {
        return new TurSEQueryValidation(Status.INVALID, message);
    }

    public static TurSEQueryValidation unavailable(String message) {
        return new TurSEQueryValidation(Status.UNAVAILABLE, message);
    }

    public static TurSEQueryValidation unsupported(String message) {
        return new TurSEQueryValidation(Status.UNSUPPORTED, message);
    }
}
