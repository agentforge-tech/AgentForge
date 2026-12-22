package cloud.changlu.agentforge.service.schedule.tool.approval;

import cloud.changlu.agentforge.service.schedule.tool.spi.ToolApprovalDescriptionFormatter;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.CreateScheduleApprovalDescriptionFormatter;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.DeleteScheduleApprovalDescriptionFormatter;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.RerunScheduleApprovalDescriptionFormatter;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.ScheduleApprovalDescriptionSupport;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.ScheduleStateApprovalDescriptionFormatter;
import cloud.changlu.agentforge.service.schedule.tool.approval.formatter.UpdateScheduleApprovalDescriptionFormatter;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ScheduleApprovalFormatterConfiguration {
    @Bean
    ToolApprovalDescriptionFormatter createScheduleApprovalFormatter(
            ScheduleApprovalDescriptionSupport support) {
        return new CreateScheduleApprovalDescriptionFormatter(support);
    }

    @Bean
    ToolApprovalDescriptionFormatter updateScheduleApprovalFormatter(
            ScheduleApprovalDescriptionSupport support) {
        return new UpdateScheduleApprovalDescriptionFormatter(support);
    }

    @Bean
    ToolApprovalDescriptionFormatter stateScheduleApprovalFormatter(
            ScheduleApprovalDescriptionSupport support) {
        return new ScheduleStateApprovalDescriptionFormatter(support);
    }

    @Bean
    ToolApprovalDescriptionFormatter rerunScheduleApprovalFormatter(
            ScheduleApprovalDescriptionSupport support) {
        return new RerunScheduleApprovalDescriptionFormatter(support);
    }

    @Bean
    ToolApprovalDescriptionFormatter deleteScheduleApprovalFormatter(
            ScheduleApprovalDescriptionSupport support) {
        return new DeleteScheduleApprovalDescriptionFormatter(support);
    }
}
