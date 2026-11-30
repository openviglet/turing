package com.viglet.turing.plugins.se;

/**
 * Result of asking a search engine whether a raw sort clause is valid.
 *
 * @param status  outcome of the check
 * @param message engine error (INVALID) or reason the check did not run
 *                (UNAVAILABLE / UNSUPPORTED); {@code null} when VALID
 * @author Gabriel Gomazako
 * @since 2026.2.9
 */
public record TurSESortValidation(Status status, String message) {

    public enum Status {
        /** The engine accepted the sort clause. */
        VALID,
        /** The engine rejected the sort clause (syntax error, unknown field...). */
        INVALID,
        /** The engine could not be reached, so the clause was not checked. */
        UNAVAILABLE,
        /** The engine does not support raw sort expressions. */
        UNSUPPORTED
    }

    public static TurSESortValidation valid() {
        return new TurSESortValidation(Status.VALID, null);
    }

    public static TurSESortValidation invalid(String message) {
        return new TurSESortValidation(Status.INVALID, message);
    }

    public static TurSESortValidation unavailable(String message) {
        return new TurSESortValidation(Status.UNAVAILABLE, message);
    }

    public static TurSESortValidation unsupported(String message) {
        return new TurSESortValidation(Status.UNSUPPORTED, message);
    }
}
