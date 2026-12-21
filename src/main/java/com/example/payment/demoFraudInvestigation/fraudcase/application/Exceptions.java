package com.example.payment.demoFraudInvestigation.fraudcase.application;

import java.util.List;

public final class Exceptions {
    private Exceptions() {}

    public static class CaseNotFoundException extends RuntimeException {
        public CaseNotFoundException(String caseId) { super("Case not found: " + caseId); }
    }

    public static class InvalidStateException extends RuntimeException {
        public InvalidStateException(String message) { super(message); }
    }

    public static class ValidationFailedException extends RuntimeException {
        private final List<String> details;
        public ValidationFailedException(List<String> details) { super("Validation failed"); this.details = details; }
        public List<String> details() { return details; }
    }

    public static class ProcessingException extends RuntimeException {
        public ProcessingException(String message) { super(message); }
    }
}
