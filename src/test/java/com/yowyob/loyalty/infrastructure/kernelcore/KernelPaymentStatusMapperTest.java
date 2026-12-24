package com.yowyob.loyalty.infrastructure.kernelcore;

import com.yowyob.loyalty.domain.wallet.model.PaymentStatus;
import com.yowyob.loyalty.infrastructure.kernelcore.adapter.KernelPaymentStatusMapper;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.assertj.core.api.Assertions.assertThat;

class KernelPaymentStatusMapperTest {

    @ParameterizedTest
    @CsvSource({"OPEN,PENDING", "PAID,COMPLETED", "CANCELLED,CANCELLED", "EXPIRED,EXPIRED"})
    void mapsThePublishedStatuses(String raw, PaymentStatus expected) {
        assertThat(KernelPaymentStatusMapper.map(raw)).isEqualTo(expected);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "SUCCESS", "SOMETHING_NEW"})
    void anUnknownStatusNeverReadsAsPaid(String raw) {
        assertThat(KernelPaymentStatusMapper.map(raw)).isEqualTo(PaymentStatus.PENDING);
    }
}
