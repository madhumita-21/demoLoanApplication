package com.example.payment.demoFraudInvestigation.fraudcase.tools;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.AccountAgeBand;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.Severity;
import com.example.payment.demoFraudInvestigation.fraudcase.domain.TransactionInput;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.ToolModels.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Training-only mock data derived from a stable SHA-256 hash of seed + purpose + masked reference.
 * The same reference always yields the same signals.
 */
public class DeterministicEvidenceSource implements EvidenceSource {
    private static final String[] CATEGORIES = {"DIGITAL_STREAMING", "ELECTRONICS", "TRAVEL", "GROCERY", "SUBSCRIPTION_BOX", "GAMING"};
    private static final String[] BANDS = {"LOW", "MEDIUM", "HIGH"};
    private static final String[] AUTH = {"CHALLENGE_FAILED", "NOT_PERFORMED", "UNAVAILABLE", "CHALLENGE_PASSED"};

    private final String seed;

    public DeterministicEvidenceSource(String seed) {
        this.seed = seed;
    }

    @Override
    public String name() {
        return "deterministic-mock/" + seed;
    }

    public static String sha256(String value) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    int bucket(String purpose, String ref, int mod) {
        String h = sha256(seed + ":" + purpose + ":" + ref);
        return (int) (Long.parseLong(h.substring(0, 8), 16) % mod);
    }

    @Override
    public TransactionDetails transaction(TransactionInput txn, List<TransactionInput> all) {
        if (txn.transactionId().startsWith("TXN-UNKNOWN")) {
            return new TransactionDetails(false, txn.transactionId(), null, null, null, null, null, null, null, null, false, List.of());
        }
        String auth = AUTH[bucket("auth", txn.transactionId(), AUTH.length)];
        boolean dup = all.stream().anyMatch(o -> !o.transactionId().equals(txn.transactionId())
                && o.merchant().equals(txn.merchant()) && o.amount().compareTo(txn.amount()) == 0
                && o.currency() == txn.currency() && withinWindow(o, txn));
        String fp = sha256(txn.merchant() + "|" + txn.amount().toPlainString() + "|" + txn.currency()).substring(0, 12);
        List<String> timeline = new ArrayList<>();
        timeline.add("AUTHORISED");
        if (txn.status().name().equals("POSTED")) timeline.add("POSTED");
        if (txn.status().name().equals("REVERSED")) timeline.add("REVERSED");
        return new TransactionDetails(true, txn.transactionId(), txn.status().name(), txn.channel().name(), txn.timestamp(),
                txn.amount(), txn.currency().name(), txn.merchant(), auth, fp, dup, timeline);
    }

    private static boolean withinWindow(TransactionInput a, TransactionInput b) {
        if (a.timestamp() == null || b.timestamp() == null) return true;
        return Duration.between(a.timestamp(), b.timestamp()).abs().compareTo(Duration.ofHours(24)) <= 0;
    }

    @Override
    public CustomerRiskSignals customer(String customerRef, AccountAgeBand band) {
        List<RiskSignal> signals = new ArrayList<>();
        if (band == AccountAgeBand.UNDER_90_DAYS) signals.add(new RiskSignal("NEW_ACCOUNT", Severity.MEDIUM, "Account younger than 90 days"));
        int velocity = bucket("velocity", customerRef, 100);
        if (velocity < 35) signals.add(new RiskSignal("SPEND_VELOCITY_SPIKE", Severity.HIGH, "Card-not-present spend well above recent baseline"));
        else if (velocity < 60) signals.add(new RiskSignal("SPEND_PATTERN_SHIFT", Severity.MEDIUM, "Spend category differs from recent pattern"));
        return new CustomerRiskSignals(band.name(), signals);
    }

    @Override
    public DeviceGeoSignals deviceGeo(String customerRef) {
        boolean newDevice = bucket("device", customerRef, 100) < 70;
        int g = bucket("geo", customerRef, 100);
        String geo = g < 50 ? "STRONG" : g < 75 ? "MODERATE" : "NONE";
        int km = switch (geo) {
            case "STRONG" -> 3000 + bucket("km", customerRef, 6000);
            case "MODERATE" -> 300 + bucket("km", customerRef, 700);
            default -> bucket("km", customerRef, 40);
        };
        int hours = 1 + bucket("hours", customerRef, 12);
        List<String> contradictions = new ArrayList<>();
        if (!newDevice && geo.equals("STRONG")) {
            contradictions.add("Known device reports a strong geo anomaly (device and location signals disagree)");
        }
        double confidence = contradictions.isEmpty() ? 0.6 + bucket("conf", customerRef, 30) / 100.0 : 0.35;
        return new DeviceGeoSignals(newDevice, geo, km, hours, confidence, contradictions);
    }

    @Override
    public MerchantRiskSignals merchant(String merchantRef) {
        String category = CATEGORIES[bucket("cat", merchantRef, CATEGORIES.length)];
        String band = BANDS[bucket("rate", merchantRef, BANDS.length)];
        List<String> flags = new ArrayList<>();
        if (band.equals("HIGH")) flags.add("HIGH_CNP_DISPUTE_RATE");
        if (bucket("new", merchantRef, 100) < 30) flags.add("RECENTLY_ONBOARDED");
        Severity sev = band.equals("HIGH") ? Severity.HIGH : band.equals("MEDIUM") ? Severity.MEDIUM : Severity.LOW;
        return new MerchantRiskSignals(category, band, flags, sev);
    }

    @Override
    public PriorDisputes priorDisputes(String customerRef) {
        int d365 = bucket("prior", customerRef, 4);
        int d90 = Math.min(d365, bucket("prior90", customerRef, 2));
        int d30 = Math.min(d90, bucket("prior30", customerRef, 2));
        return new PriorDisputes(d30, d90, d365, d365 == 0 ? "No recent disputes" : "Outcomes summarised by band only (training data)");
    }
}
