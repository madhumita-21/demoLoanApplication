package com.example.payment.demoFraudInvestigation.fraudcase;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.payment.demoFraudInvestigation.fraudcase.domain.AccountAgeBand;
import com.example.payment.demoFraudInvestigation.fraudcase.tools.DeterministicEvidenceSource;
import org.junit.jupiter.api.Test;

class DeterministicEvidenceSourceTest {
    @Test
    void t11_sameReferenceReturnsSameSignals() {
        var a = new DeterministicEvidenceSource("training-v1");
        var b = new DeterministicEvidenceSource("training-v1");
        assertThat(a.deviceGeo("CUST-9F2A")).isEqualTo(b.deviceGeo("CUST-9F2A"));
        assertThat(a.customer("CUST-9F2A", AccountAgeBand.OVER_2_YEARS)).isEqualTo(b.customer("CUST-9F2A", AccountAgeBand.OVER_2_YEARS));
        assertThat(a.merchant("MRC-STREAM-14")).isEqualTo(b.merchant("MRC-STREAM-14"));
        assertThat(a.priorDisputes("CUST-9F2A")).isEqualTo(b.priorDisputes("CUST-9F2A"));
    }

    @Test
    void sampleCustomerProducesNewDeviceAndStrongGeoAnomaly() {
        var d = new DeterministicEvidenceSource("training-v1").deviceGeo("CUST-9F2A");
        assertThat(d.newDevice()).isTrue();
        assertThat(d.geoAnomaly()).isEqualTo("STRONG");
    }

    @Test
    void knownDeviceWithStrongGeoIsReportedAsContradiction() {
        var d = new DeterministicEvidenceSource("training-v1").deviceGeo("CUST-1A01");
        assertThat(d.newDevice()).isFalse();
        assertThat(d.contradictions()).hasSize(1);
        assertThat(d.confidence()).isLessThan(0.6);
    }

    @Test
    void differentSeedChangesSignalsSomewhere() {
        var a = new DeterministicEvidenceSource("training-v1");
        var b = new DeterministicEvidenceSource("training-v2");
        boolean differs = false;
        for (int i = 0; i < 30; i++) differs |= !a.deviceGeo("CUST-X" + i).equals(b.deviceGeo("CUST-X" + i));
        assertThat(differs).isTrue();
    }
}
