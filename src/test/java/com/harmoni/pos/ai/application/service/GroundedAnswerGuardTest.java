package com.harmoni.pos.ai.application.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class GroundedAnswerGuardTest {

    private final GroundedAnswerGuard guard = new GroundedAnswerGuard();

    @Test
    void keepsAnswerWhenFiguresAreInContext() {
        String answer = "Sales were Rp 1.000.000 from 20 transactions, 60% paid by cash.";

        assertThat(guard.guard(answer, "Sales: Rp 1.000.000\nTransactions: 20\nPayment: Cash 60%"))
                .isEqualTo(answer);
    }

    @Test
    void rejectsAnswerWithInventedAmount() {
        String answer = "Profit was Rp 250.000 after costs.";

        assertThat(guard.guard(answer, "Sales: Rp 1.000.000\nTransactions: 20"))
                .isEqualTo(GroundedAnswerGuard.UNVERIFIED);
    }

    @Test
    void ignoresSingleDigitListMarkers() {
        String answer = "1. Improve staffing\n2. Promote coffee";

        assertThat(guard.guard(answer, "Sales: Rp 1.000.000")).isEqualTo(answer);
    }
}
