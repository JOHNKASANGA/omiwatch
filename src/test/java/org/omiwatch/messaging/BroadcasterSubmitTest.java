package org.omiwatch.messaging;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.util.concurrent.Executor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.omiwatch.config.CoordinatorProperties;
import org.omiwatch.domain.AlertStatus;
import org.omiwatch.repo.AlertRepository;
import org.omiwatch.repo.PersonRepository;
import org.omiwatch.service.Messages;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.task.TaskRejectedException;

/** Queue-full and task-failure handling for broadcasts, with a fake executor. */
@ExtendWith(OutputCaptureExtension.class)
class BroadcasterSubmitTest {

    private final AlertRepository alerts = mock(AlertRepository.class);

    private Broadcaster broadcaster(Executor executor) {
        return new Broadcaster(alerts, mock(PersonRepository.class), mock(MessageSender.class),
                mock(Messages.class), new CoordinatorProperties(""), executor, Clock.systemUTC());
    }

    /** Full queue: the alert is not touched (stays APPROVED) and the log names it. */
    @Test
    void rejectedBroadcastLogsAlertId(CapturedOutput output) {
        Executor full = task -> {
            throw new TaskRejectedException("full");
        };
        broadcaster(full).onApproved(new AlertApproved(42));
        verify(alerts, never()).moveStatus(anyLong(), any(), any());
        assertThat(output).contains("Broadcast of alert 42 not queued");
    }

    /** Task fails mid-way: the alert goes back to APPROVED and the log names it. */
    @Test
    void failedBroadcastResetsAndLogs(CapturedOutput output) {
        when(alerts.moveStatus(7L, AlertStatus.APPROVED, AlertStatus.SENDING)).thenReturn(1);
        when(alerts.findById(7L)).thenThrow(new org.springframework.dao.DataAccessResourceFailureException("db down"));
        Executor inline = Runnable::run;
        broadcaster(inline).onApproved(new AlertApproved(7));
        verify(alerts).moveStatus(7L, AlertStatus.SENDING, AlertStatus.APPROVED);
        assertThat(output).contains("Broadcast of alert 7 failed");
    }
}
