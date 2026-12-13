package cloud.changlu.agentforge.service.schedule.exception;

/**
 * Indicates that a schedule API request cannot be parsed or validated. Host applications may map
 * this exception to their own HTTP error envelope.
 */
public class ScheduleValidationException extends IllegalArgumentException {

    public ScheduleValidationException(String message) {
        super(message);
    }

    public ScheduleValidationException(String message, Throwable cause) {
        super(message, cause);
    }
}
