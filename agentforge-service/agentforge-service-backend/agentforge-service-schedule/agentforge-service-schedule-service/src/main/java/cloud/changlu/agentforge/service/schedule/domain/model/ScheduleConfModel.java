package cloud.changlu.agentforge.service.schedule.domain.model;

import com.fasterxml.jackson.annotation.JsonAlias;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class ScheduleConfModel {

    @JsonProperty("scheduleType")
    @JsonAlias("schedule_type")
    private Integer scheduleType;

    @JsonProperty("cronType")
    @JsonAlias("cron_type")
    private Integer cronType;

    @JsonProperty("displayType")
    @JsonAlias("display_type")
    private String displayType;

    private String conf;
}
