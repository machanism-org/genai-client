package org.machanism.machai.process.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.Collections;
import java.util.Map;

import org.junit.jupiter.api.Test;

class ToolModelAndExceptionTest {

    @Test
    void commandResult_roundTripsMessageExitCodeAndLogReport() {
        // Arrange
        CommandResult result = new CommandResult();
        String message = "completed";
        Map<String, Object> logReport = Collections.<String, Object>singletonMap("duration", 12);

        // Act
        result.setMessage(message);
        result.setExitCode(7);
        result.setLog(logReport);

        // Assert
        assertEquals(message, result.getMessage());
        assertEquals(7, result.getExitCode());
        assertSame(logReport, result.getLogReport());

        // Act: the explicit setter is an equivalent supported assignment path.
        Map<String, Object> replacementReport = Collections.<String, Object>singletonMap("status", "ok");
        result.setLogReport(replacementReport);

        // Assert
        assertSame(replacementReport, result.getLogReport());
    }

    @Test
    void commandResult_defaultsToNullValuesAndZeroExitCode() {
        // Arrange / Act
        CommandResult result = new CommandResult();

        // Assert
        assertNull(result.getMessage());
        assertEquals(0, result.getExitCode());
        assertNull(result.getLogReport());
    }

    @Test
    void endTaskException_supportsExplicitAndDefaultMessages() {
        // Arrange
        String message = "workflow finished";

        // Act
        EndTaskException explicit = new EndTaskException(message);
        EndTaskException defaultMessage = new EndTaskException();

        // Assert
        assertEquals(message, explicit.getMessage());
        assertNull(explicit.getCause());
        assertEquals("Operation cancelled by user.", defaultMessage.getMessage());
        assertNull(defaultMessage.getCause());
        assertTrue(explicit instanceof ToolException);
    }

    @Test
    void toolException_constructorsPreserveMessageCauseAndStackTraceOptions() {
        // Arrange
        IllegalArgumentException cause = new IllegalArgumentException("invalid argument");

        // Act
        ToolException empty = new ToolException();
        ToolException withMessage = new ToolException("failed");
        ToolException withCause = new ToolException(cause);
        ToolException withMessageAndCause = new ToolException("wrapped", cause);
        ToolException withoutSuppressionOrStack =
                new ToolException("quiet", cause, false, false);

        // Assert
        assertNull(empty.getMessage());
        assertNull(empty.getCause());
        assertEquals("failed", withMessage.getMessage());
        assertNull(withMessage.getCause());
        assertSame(cause, withCause.getCause());
        assertEquals(cause.toString(), withCause.getMessage());
        assertEquals("wrapped", withMessageAndCause.getMessage());
        assertSame(cause, withMessageAndCause.getCause());
        assertEquals("quiet", withoutSuppressionOrStack.getMessage());
        assertSame(cause, withoutSuppressionOrStack.getCause());
        assertFalse(withoutSuppressionOrStack.getStackTrace().length > 0);
    }
}
