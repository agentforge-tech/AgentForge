package cloud.changlu.agentforge.service.schedule.domain.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class AgentTaskCountDto {

    private String aid;

    private Integer taskCount;
}
