package com.syfe.finance.transaction;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class SummaryRepositoryTest {
    private final DataSource source = mock(DataSource.class);
    private final Connection connection = mock(Connection.class);
    private final PreparedStatement deletion = mock(PreparedStatement.class);
    private final PreparedStatement adjustment = mock(PreparedStatement.class);
    private final LedgerEntry entry = new LedgerEntry(1, 2, LocalDate.of(2024, 2, 1), new BigDecimal("100.01"));
    private final SummaryRepository repository = new SummaryRepository(JdbcClient.create(source));

    @BeforeEach
    void prepare() throws SQLException {
        when(source.getConnection()).thenReturn(connection);
        when(connection.prepareStatement(startsWith("DELETE"))).thenReturn(deletion);
        when(connection.prepareStatement(startsWith("UPDATE"))).thenReturn(adjustment);
    }

    @Test
    void finalContributionDeletesWithoutIssuingAnUpdate() throws SQLException {
        when(deletion.executeUpdate()).thenReturn(1);
        assertThat(repository.remove(entry)).isOne();
        verifyNoInteractions(adjustment);
    }

    @Test
    void remainingContributionsAreDecrementedOnce() throws SQLException {
        when(deletion.executeUpdate()).thenReturn(0);
        when(adjustment.executeUpdate()).thenReturn(1);
        assertThat(repository.remove(entry)).isOne();
        var order = inOrder(deletion, adjustment);
        order.verify(deletion).executeUpdate();
        order.verify(adjustment).executeUpdate();
    }

    @Test
    void missingAdjustmentIsReportedToTheCaller() throws SQLException {
        when(adjustment.executeUpdate()).thenReturn(0);
        assertThat(repository.adjust(entry, new BigDecimal("-1.01"))).isZero();
        verify(adjustment).executeUpdate();
    }
}
