package dev.esteladac.minevanced.plugin.core;

public record SwapResult(Outcome outcome, String message) {
    public enum Outcome {
        APPLIED,
        RESTART_REQUIRED,
        FAILED
    }

    public static SwapResult applied(String message) {
        return new SwapResult(Outcome.APPLIED, message);
    }

    public static SwapResult restartRequired(String message) {
        return new SwapResult(Outcome.RESTART_REQUIRED, message);
    }

    public static SwapResult failed(String message) {
        return new SwapResult(Outcome.FAILED, message);
    }

    public boolean applied() {
        return outcome == Outcome.APPLIED;
    }
}
