package cloud.changlu.agentforge.service.schedule.tool;

import cloud.changlu.agentforge.service.schedule.tool.exception.ScheduleToolException;
import cloud.changlu.agentforge.service.schedule.tool.domain.schedule.ScheduleSpec;
import cloud.changlu.agentforge.service.schedule.domain.model.ScheduleConfModel;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.scheduling.support.CronExpression;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ScheduleExpressionCompilerTest {
    private final ObjectMapper mapper = new ObjectMapper();
    private final ScheduleExpressionCompiler compiler = new ScheduleExpressionCompiler(mapper);

    @Test
    void compilesDailyAndWeeklyToSchedulerCompatibleCron() throws Exception {
        ScheduleSpec daily = new ScheduleSpec();
        daily.setType("DAILY");
        daily.setTime("09:30");
        ScheduleConfModel dailyModel =
                mapper.readValue(compiler.compile(daily), ScheduleConfModel.class);
        assertEquals("0 30 9 * * ?", dailyModel.getConf());
        assertDoesNotThrow(() -> CronExpression.parse(dailyModel.getConf()));

        ScheduleSpec weekly = new ScheduleSpec();
        weekly.setType("WEEKLY");
        weekly.setTime("10:00");
        weekly.setWeekdays(Arrays.asList(1, 2, 3, 4, 5));
        ScheduleConfModel weeklyModel =
                mapper.readValue(compiler.compile(weekly), ScheduleConfModel.class);
        assertEquals("0 0 10 ? * 1,2,3,4,5", weeklyModel.getConf());
        assertDoesNotThrow(() -> CronExpression.parse(weeklyModel.getConf()));
    }

    @Test
    void rejectsAmbiguousOrInvalidSchedule() {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType("DAILY");
        spec.setTime("早上");
        assertThrows(ScheduleToolException.class, () -> compiler.compile(spec));
    }

    @Test
    void acceptsExplicitSpringCronWithSafeInterval() throws Exception {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType("CRON");
        spec.setCronExpression("0 0 9 ? * MON-FRI");

        ScheduleConfModel model = mapper.readValue(compiler.compile(spec), ScheduleConfModel.class);

        assertEquals("custom", model.getDisplayType());
        assertEquals("0 0 9 ? * MON-FRI", model.getConf());
        assertDoesNotThrow(() -> CronExpression.parse(model.getConf()));
    }

    @Test
    void ignoresSchemaDefaultsForUnusedScheduleFields() throws Exception {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType("CRON");
        spec.setCronExpression("0 0/5 * * * *");
        // 部分模型会根据 JSON Schema 补齐这些默认值，它们应被视为未提供。
        spec.setDateTime("");
        spec.setTime("");
        spec.setDayOfMonth(0);
        spec.setWeekdays(Collections.emptyList());

        ScheduleConfModel model = mapper.readValue(compiler.compile(spec), ScheduleConfModel.class);

        assertEquals("0 0/5 * * * *", model.getConf());
    }

    @Test
    void ignoresSchemaDefaultsWhenUpdatingWeeklySchedule() throws Exception {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType("WEEKLY");
        spec.setTime("10:00");
        spec.setWeekdays(Arrays.asList(1, 2, 3, 4, 5));
        spec.setCronExpression("");
        spec.setDateTime("");
        spec.setDayOfMonth(0);

        ScheduleConfModel model = mapper.readValue(compiler.compile(spec), ScheduleConfModel.class);

        assertEquals("0 0 10 ? * 1,2,3,4,5", model.getConf());
    }

    @Test
    void rejectsUnsafeOrAmbiguousCustomCron() {
        ScheduleSpec tooFrequent = new ScheduleSpec();
        tooFrequent.setType("CRON");
        tooFrequent.setCronExpression("0 * * * * *");
        assertThrows(ScheduleToolException.class, () -> compiler.compile(tooFrequent));

        ScheduleSpec unixFiveFields = new ScheduleSpec();
        unixFiveFields.setType("CRON");
        unixFiveFields.setCronExpression("0 9 * * 1-5");
        assertThrows(ScheduleToolException.class, () -> compiler.compile(unixFiveFields));

        ScheduleSpec mixedFields = new ScheduleSpec();
        mixedFields.setType("CRON");
        mixedFields.setCronExpression("0 0 9 ? * MON-FRI");
        mixedFields.setTime("09:00");
        assertThrows(ScheduleToolException.class, () -> compiler.compile(mixedFields));

        ScheduleSpec mixedPositiveDay = new ScheduleSpec();
        mixedPositiveDay.setType("CRON");
        mixedPositiveDay.setCronExpression("0 0 9 ? * MON-FRI");
        mixedPositiveDay.setDayOfMonth(1);
        assertThrows(ScheduleToolException.class, () -> compiler.compile(mixedPositiveDay));
    }

    @Test
    void returnsThreeUpcomingExecutionsInRequestedTimezone() {
        ScheduleSpec spec = new ScheduleSpec();
        spec.setType("DAILY");
        spec.setTime("09:00");

        List<String> values = compiler.nextExecutions(spec, "Asia/Shanghai", 3);

        assertEquals(3, values.size());
        assertTrue(values.stream().allMatch(value -> value.endsWith("09:00:00")));
    }

    @Test
    void rejectsPastOneTimeExecutionAndInvalidTimezone() {
        ScheduleSpec once = new ScheduleSpec();
        once.setType("ONCE");
        once.setDateTime("2020-01-01T09:00:00");
        assertThrows(
                ScheduleToolException.class,
                () -> compiler.nextExecutions(once, "Asia/Shanghai", 3));

        ScheduleSpec daily = new ScheduleSpec();
        daily.setType("DAILY");
        daily.setTime("09:00");
        assertThrows(
                ScheduleToolException.class,
                () -> compiler.nextExecutions(daily, "invalid/timezone", 3));
    }
}
